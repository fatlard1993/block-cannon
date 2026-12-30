package justfatlard.block_cannon;

import java.util.Comparator;
import justfatlard.pandorical.api.PandoricalApi;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ProjectileDeflection;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.entity.projectile.throwableitemprojectile.Snowball;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

/**
 * What was fired, on its way. A thrown snowball to every client, which knows how one flies and so
 * needs telling little; a real projectile on the server, with an owner, so that whatever already
 * judges an arrow judges this: glue, a ship's hull, a team that will not hurt its own.
 */
public final class CannonShot extends Snowball {
	/** Long enough to cross any world anybody can see; a shot still going then has been caught by something. */
	private static final int LONGEST_FLIGHT = 600;
	private static final double BOUNCE = 0.75;

	private int powder = 1;
	private int bounced;

	public CannonShot(EntityType<? extends CannonShot> type, Level level) {
		super(type, level);
	}

	static CannonShot of(ServerLevel level, ItemStack load, int powder) {
		CannonShot shot = new CannonShot(BlockCannon.SHOT, level);
		shot.setItem(load);
		shot.powder = powder;
		return shot;
	}

	int powder() {
		return powder;
	}

	/** Draws what was fired at its full size, tumbling, for as long as it flies. */
	private void dress(ServerLevel level) {
		Barrel.Part drawn = Barrel.Part.showing(level, getItem());
		drawn.pose(new Vector3f(0, -getBbHeight() / 2, 0), new Quaternionf(), 0);
		drawn.setPos(position());
		if (!drawn.startRiding(this, true, false)) return;
		level.addFreshEntity(drawn);
		PandoricalApi.displaySpins().spin(drawn, new Vector3f(), new Vector3f(1, 0, 0.35F).normalize(), 14F, 0);
	}

	@Override
	public void tick() {
		if (level() instanceof ServerLevel level) {
			if (getPassengers().isEmpty()) dress(level);
			// Nothing is loaded for a shot: at the edge of what is, it comes down where it is.
			Vec3 next = position().add(getDeltaMovement());
			if (tickCount > LONGEST_FLIGHT || !level.isPositionEntityTicking(BlockPos.containing(next)) || !Land.ready(level, position(), next, 2)) {
				Landing.drop(level, position(), getItem());
				end();
				return;
			}
			LivingEntity reached = reached(level);
			if (reached != null && hitTargetOrDeflectSelf(new EntityHitResult(reached, position())) == ProjectileDeflection.NONE) return;
			level.sendParticles(ParticleTypes.SMOKE, getX(), getY(), getZ(), 1, 0.1, 0.1, 0.1, 0);
		}
		super.tick();
	}

	/**
	 * Whoever it is already up against. The game allows a thrown thing a wider miss each tick of its first
	 * eight and looks only for a way in from outside, so one that ends a tick just short of somebody starts
	 * the next inside that, and would be carried through them.
	 */
	private @Nullable LivingEntity reached(ServerLevel level) {
		double miss = ProjectileUtil.computeMargin(this);
		Vec3 here = position();
		return level.getEntitiesOfClass(LivingEntity.class, new AABB(here, here).inflate(miss), this::canHitEntity).stream()
			.min(Comparator.comparingDouble(each -> each.getBoundingBox().getCenter().distanceToSqr(here))).orElse(null);
	}

	@Override
	protected void onHit(HitResult hit) {
		if (!(level() instanceof ServerLevel level)) return;
		if (hit instanceof BlockHitResult struck) {
			if (!Aboard.atSea(level, struck.getBlockPos())) {
				BlockState state = level.getBlockState(struck.getBlockPos());
				state.onProjectileHit(level, state, struck, this);
			}
			if (bounced < Effects.of(getItem()).bounces()) {
				bounce(level, struck);
				return;
			}
		}
		Landing.land(level, this, hit);
		end();
	}

	private void bounce(ServerLevel level, BlockHitResult struck) {
		bounced++;
		Vec3 way = getDeltaMovement();
		Vec3 face = Aboard.face(level, struck);
		setDeltaMovement(way.subtract(face.scale(2 * way.dot(face))).scale(BOUNCE));
		setPos(struck.getLocation().add(face.scale(0.05)));
		needsSync = true;
		SoundEvents.SLIME_BLOCK.fallSound().ifPresent(sound ->
			level.playSound(null, getX(), getY(), getZ(), sound.value(), SoundSource.BLOCKS, 1.5F, 0.8F));
		level.sendParticles(ParticleTypes.ITEM_SLIME, getX(), getY(), getZ(), 12, 0.3, 0.3, 0.3, 0.1);
	}

	private void end() {
		getPassengers().forEach(Entity::discard);
		discard();
	}

	/** The item it carries is the block itself, which no portal should be able to split in two. */
	@Override
	public boolean canUsePortal(boolean ignorePassenger) {
		return false;
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
		super.addAdditionalSaveData(output);
		output.putInt("powder", powder);
		output.putInt("bounced", bounced);
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
		super.readAdditionalSaveData(input);
		powder = Math.clamp(input.getIntOr("powder", 1), 1, Ballistics.MOST_POWDER);
		bounced = input.getIntOr("bounced", 0);
	}
}
