package justfatlard.block_cannon;

import java.util.HashSet;
import java.util.Set;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** Sends shots off, and keeps count of those still flying. */
public final class Shots {
	private Shots() {}

	private static final Set<CannonShot> FLYING = new HashSet<>();

	/** How far a spray reaches, and how wide: the cosine of the angle off the barrel's line. */
	private static final double SPRAY_REACH = 12;
	private static final double SPRAY_WIDTH = Math.cos(Math.toRadians(18));

	/** What water leaves a thrown thing of its speed each tick. */
	private static final double IN_WATER = 0.8;

	static void register() {
		ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
			if (entity instanceof CannonShot shot) FLYING.add(shot);
		});
		ServerEntityEvents.ENTITY_UNLOAD.register((entity, level) -> {
			if (entity instanceof CannonShot shot) FLYING.remove(shot);
		});
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> FLYING.clear());
	}

	/** Whether another may go up. */
	static boolean room() {
		return FLYING.size() < Config.get().shotsInTheAir;
	}

	/**
	 * Fires a load. Every cannon's shot starts here, and anything else that wants one can start here too.
	 *
	 * @param by whose shot it is, for blame, kills and what they may touch; null for nobody, whose shot
	 *     harms no player and changes no block
	 * @param pivot where the barrel turns, inside the cannon's own block
	 * @return whether it went
	 */
	public static boolean fire(ServerLevel level, @Nullable Entity by, ItemStack load, int powder, Vec3 pivot, float yaw, float pitch) {
		return fire(level, by, load, powder, Berth.ashore(pivot), yaw, pitch);
	}

	static boolean fire(ServerLevel level, @Nullable Entity by, ItemStack load, int powder, Berth berth, float yaw, float pitch) {
		Vec3 pivot = berth.pivot();
		// At the edge of what is loaded, a look along the barrel would hold the server until the land there is made.
		if (!room() || !Land.ready(level, pivot, SPRAY_REACH + 2)) return false;
		Vec3 along = along(yaw, pitch);
		Vec3 muzzle = muzzle(berth, along, yaw, pitch);
		Effect effect = Effects.of(load);

		if (effect.spray()) {
			spray(level, by, load, powder, effect, muzzle, along, berth);
		} else {
			CannonShot shot = shot(level, by, load, powder, muzzle, berth);
			shot.setDeltaMovement(along.scale(Ballistics.speed(powder) * effect.speed()).add(berth.drift()));
			if (!level.addFreshEntity(shot)) return false;
		}
		Vec3 smoke = pivot.add(along.scale(1.5));
		level.sendParticles(ParticleTypes.EXPLOSION, smoke.x, smoke.y, smoke.z, 1, 0, 0, 0, 0);
		level.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, smoke.x, smoke.y, smoke.z, 4 + powder, 0.2, 0.2, 0.2, 0.02);
		level.playSound(null, pivot.x, pivot.y, pivot.z, SoundEvents.GENERIC_EXPLODE, SoundSource.BLOCKS, 1.5F + powder * 0.2F, 1.5F - powder * 0.07F);
		return true;
	}

	private static Vec3 along(float yaw, float pitch) {
		double[] way = Ballistics.direction(yaw, pitch);
		return new Vec3(way[0], way[1], way[2]);
	}

	private static Vec3 muzzle(Berth berth, Vec3 along, float yaw, float pitch) {
		return berth.pivot().add(along.scale(Ballistics.exit(0.5, CannonBlockEntity.PIVOT, 0.5, Ballistics.direction(yaw - berth.turned(), pitch)) + 0.02));
	}

	/**
	 * Where a shot fired now would first strike the world or a ship, moved a tick at a time as {@link CannonShot}
	 * moves. Null for a spray, which goes nowhere, and for one that leaves the land that is loaded or the world.
	 */
	static @Nullable Vec3 landing(ServerLevel level, ItemStack load, int powder, Berth berth, float yaw, float pitch) {
		Effect effect = Effects.of(load);
		if (effect.spray()) return null;
		Vec3 along = along(yaw, pitch);
		Vec3 at = muzzle(berth, along, yaw, pitch);
		Vec3 going = along.scale(Ballistics.speed(powder) * effect.speed()).add(berth.drift());
		CannonShot unfired = shot(level, null, load, powder, at, berth);
		for (int tick = 0; tick < CannonShot.LONGEST_FLIGHT; tick++) {
			if (!Land.ready(level, at, at.add(going), 2)) return null;
			double left = level.getFluidState(BlockPos.containing(at)).is(FluidTags.WATER) ? IN_WATER : Ballistics.DRAG;
			going = going.add(0, -Ballistics.GRAVITY, 0).scale(left);
			Vec3 next = at.add(going);
			if (next.y < level.getMinY()) return null;
			var found = level.clip(new ClipContext(at, next, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, unfired));
			found = Aboard.between(level, unfired, at, next, found);
			if (found.getType() != HitResult.Type.MISS) return found.getLocation();
			at = next;
		}
		return null;
	}

	private static CannonShot shot(ServerLevel level, @Nullable Entity by, ItemStack load, int powder, Vec3 muzzle, Berth berth) {
		CannonShot shot = CannonShot.of(level, load, powder);
		shot.setPos(muzzle);
		shot.setOwner(by);
		berth.leaving().accept(shot);
		return shot;
	}

	/** Everything alive in a cone in front of the muzzle, and in its sight, is hit: less the further off. */
	private static void spray(ServerLevel level, @Nullable Entity by, ItemStack load, int powder, Effect effect, Vec3 muzzle, Vec3 along, Berth berth) {
		if (load.getItem() instanceof BlockItem block) {
			var dust = new BlockParticleOption(ParticleTypes.BLOCK, block.getBlock().defaultBlockState());
			for (int far = 1; far <= SPRAY_REACH; far += 2) {
				Vec3 at = muzzle.add(along.scale(far));
				level.sendParticles(dust, at.x, at.y, at.z, 24, far * 0.12, far * 0.12, far * 0.12, 0.15);
			}
		}
		Landing.Harm harm = new Landing.Harm(level, null, by);
		for (LivingEntity near : level.getEntitiesOfClass(LivingEntity.class, new AABB(muzzle, muzzle).inflate(SPRAY_REACH), harm::may)) {
			if (near == by) continue;
			Vec3 to = near.getBoundingBox().getCenter().subtract(muzzle);
			double far = to.length();
			if (far > SPRAY_REACH || far > 1.0E-3 && to.scale(1 / far).dot(along) < SPRAY_WIDTH) continue;
			Vec3 middle = near.getBoundingBox().getCenter();
			var found = level.clip(new ClipContext(muzzle, middle, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, near));
			// A ship's side at sea stops only what is shot at it, so each grain is asked about as a shot that never flies.
			var between = Aboard.between(level, shot(level, by, load, powder, muzzle, berth), muzzle, middle, found);
			if (between.getType() != HitResult.Type.MISS) continue;
			double share = 1 - 0.7 * far / SPRAY_REACH;
			harm.hurt(near, effect.damage(Loads.hardness(load), powder) * share);
			harm.shove(near, along, effect.shove() * share);
			effect.burst().ifPresent(burst -> harm.burst(near, burst));
		}
		if (effect.lands() != Effect.Lands.SPENT) Landing.drop(level, muzzle, load);
	}
}
