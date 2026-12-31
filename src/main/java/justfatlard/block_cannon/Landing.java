package justfatlard.block_cannon;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.npc.villager.AbstractVillager;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.ExplosionDamageCalculator;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.LiquidBlockContainer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * What a shot does where it comes down.
 *
 * <p>Nothing here changes the world by a way of its own. A block goes down as its gunner placing it,
 * a bucket as its gunner emptying it, and a blast is an explosion of their shot's: the same three
 * doors every mod that protects something already stands at, so what a gunner may not do by hand
 * their cannon may not do either. A shot nobody answers for changes no block at all.
 */
final class Landing {
	private Landing() {}

	private static final ResourceKey<DamageType> SHOT = ResourceKey.create(Registries.DAMAGE_TYPE, BlockCannon.id("shot"));

	static void land(ServerLevel level, CannonShot shot, HitResult hit) {
		ItemStack load = shot.getItem().copy();
		Effect effect = Effects.of(load);
		Vec3 at = hit.getLocation();
		Vec3 way = shot.getDeltaMovement().normalize();
		Entity by = shot.getOwner();
		// A blast looks about twice its size round it, and all of that has to be there to look at.
		double reach = Math.max(effect.blast().map(blast -> blast.radius(shot.powder()) * 2).orElse(0.0), effect.burst().map(Effect.Burst::radius).orElse(0.0));
		if (!Land.ready(level, at, reach + 2)) {
			drop(level, at, load);
			return;
		}
		Harm harm = new Harm(level, shot, by);

		boolean worn = false;
		if (hit instanceof EntityHitResult struck) {
			Entity target = struck.getEntity();
			if (harm.may(target)) {
				harm.hurt(target, effect.damage(Loads.hardness(load), shot.powder()));
				if (target instanceof LivingEntity living) {
					harm.shove(living, way, effect.shove() * Ballistics.force(shot.powder()) * 1.5);
					worn = effect.wear() && harm.moves(living) && wear(living, load);
				}
			}
		}
		thud(level, at, load);
		effect.burst().ifPresent(burst -> burst(level, shot, harm, burst, at));
		boolean blew = effect.blast().isPresent() && blast(level, shot, harm, effect.blast().get(), before(level, hit));
		if (Targets.Answering.now != null && by instanceof ServerPlayer gunner) {
			Targets.Answering.now.landed(level, gunner, hit, effect, effect.damage(Loads.hardness(load), shot.powder()), shot.powder(), blew, mayChange(gunner));
		}

		if (worn) return;
		// TNT that the world's rules keep from going off is still somebody's TNT.
		if (effect.lands() == Effect.Lands.SPENT && (effect.blast().isEmpty() || blew)) return;
		// Nothing is built or spilled on a ship under way; what hurts one in a fleet battle has been done above.
		boolean ship = hit instanceof BlockHitResult struck && Aboard.atSea(level, struck.getBlockPos());
		if (!ship && effect.lands() == Effect.Lands.PLACED && by instanceof ServerPlayer gunner && mayChange(gunner)) {
			if (Loads.isBucket(load)) {
				if (empty(level, gunner, load, reach(hit))) load = new ItemStack(Items.BUCKET);
			} else if (hit instanceof BlockHitResult struck && place(level, gunner, load, struck)) {
				return;
			}
		}
		drop(level, at, load);
	}

	/** Just short of the face it hit: from inside the block itself a blast is spent before it is out of it. */
	private static Vec3 before(ServerLevel level, HitResult hit) {
		return hit instanceof BlockHitResult struck ? hit.getLocation().add(Aboard.face(level, struck).scale(0.3)) : hit.getLocation();
	}

	private static boolean mayChange(ServerPlayer gunner) {
		return Config.get().shotsChangeBlocks && gunner.mayBuild();
	}

	/** Where a bucket spills: on the block it hit, or at the feet of who it hit. */
	private static BlockHitResult reach(HitResult hit) {
		if (hit instanceof BlockHitResult struck) return struck;
		BlockPos feet = ((EntityHitResult) hit).getEntity().blockPosition();
		return new BlockHitResult(hit.getLocation(), Direction.UP, feet.below(), false);
	}

	/** The block put down against what it hit, as its gunner would put it there. */
	private static boolean place(ServerLevel level, ServerPlayer gunner, ItemStack load, BlockHitResult hit) {
		if (!(load.getItem() instanceof BlockItem block) || hit.isWorldBorderHit() || gunner.level() != level) return false;
		ShotPlace context = new ShotPlace(level, gunner, load, hit);
		BlockPos into = context.getClickedPos();
		if (!level.mayInteract(gunner, into) || !gunner.mayUseItemAt(into, hit.getDirection(), load)) return false;
		return block.place(context).consumesAction();
	}

	private static boolean empty(ServerLevel level, ServerPlayer gunner, ItemStack load, BlockHitResult hit) {
		// Milk goes over whoever is there, and none of it on the ground.
		if (load.is(Items.MILK_BUCKET)) return true;
		if (!(load.getItem() instanceof BucketItem bucket)) return place(level, gunner, load, hit);
		if (hit.isWorldBorderHit() || gunner.level() != level) return false;
		BlockPos struck = hit.getBlockPos();
		BlockState state = level.getBlockState(struck);
		boolean inside = bucket.getContent() == Fluids.WATER && state.getBlock() instanceof LiquidBlockContainer;
		BlockPos into = inside || state.canBeReplaced() ? struck : struck.relative(hit.getDirection());
		if (!level.mayInteract(gunner, into) || !gunner.mayUseItemAt(into, hit.getDirection(), load)) return false;
		if (!bucket.emptyContents(gunner, level, into, null)) return false;
		bucket.checkExtraContent(gunner, level, load, into);
		return true;
	}

	private static boolean wear(LivingEntity who, ItemStack load) {
		if (!who.getItemBySlot(EquipmentSlot.HEAD).isEmpty()) return false;
		who.setItemSlot(EquipmentSlot.HEAD, load.copy());
		if (who instanceof Mob mob) mob.setGuaranteedDrop(EquipmentSlot.HEAD);
		return true;
	}

	/** Whether it went off. */
	private static boolean blast(ServerLevel level, CannonShot shot, Harm harm, Effect.Blast blast, Vec3 at) {
		Entity by = harm.by();
		if (!level.getGameRules().get(GameRules.TNT_EXPLODES)) return false;
		boolean changes = by instanceof ServerPlayer gunner ? mayChange(gunner)
			: by instanceof Mob && Config.get().shotsChangeBlocks && level.getGameRules().get(GameRules.MOB_GRIEFING);
		level.explode(shot, null, harm.blast(blast.hurts(), pos -> shot.mayInteract(level, pos) && shot.mayInteract(level, pos.below())), at.x, at.y, at.z, (float) blast.radius(shot.powder()),
			blast.fire() && changes, blast.breaks() && changes ? Level.ExplosionInteraction.TNT : Level.ExplosionInteraction.NONE);
		return true;
	}

	private static void burst(ServerLevel level, CannonShot shot, Harm harm, Effect.Burst burst, Vec3 at) {
		for (LivingEntity near : level.getEntitiesOfClass(LivingEntity.class, new AABB(at, at).inflate(burst.radius()),
				who -> who.position().distanceToSqr(at) <= burst.radius() * burst.radius())) {
			if (burst.cure()) near.removeAllEffects();
			if (burst.douse()) near.clearFire();
			if (harm.may(near)) harm.burst(near, burst);
		}
		if (burst.douse() && harm.by() instanceof ServerPlayer gunner && mayChange(gunner)) {
			int reach = (int) Math.ceil(burst.radius());
			BlockPos middle = BlockPos.containing(at);
			for (BlockPos pos : BlockPos.betweenClosed(middle.offset(-reach, -reach, -reach), middle.offset(reach, reach, reach))) {
				if (level.getBlockState(pos).getBlock() instanceof BaseFireBlock && shot.mayInteract(level, pos)) {
					level.removeBlock(pos, false);
				}
			}
		}
		if (burst.freeze() > 0) puff(level, ParticleTypes.SNOWFLAKE, at, burst.radius());
		if (burst.burn() > 0) puff(level, ParticleTypes.FLAME, at, burst.radius());
		if (burst.douse()) puff(level, ParticleTypes.SPLASH, at, burst.radius());
		if (burst.cure()) puff(level, ParticleTypes.HAPPY_VILLAGER, at, burst.radius());
		if (!burst.brews().isEmpty()) puff(level, ParticleTypes.END_ROD, at, burst.radius());
	}

	private static void puff(ServerLevel level, net.minecraft.core.particles.ParticleOptions what, Vec3 at, double radius) {
		level.sendParticles(what, at.x, at.y + 0.5, at.z, (int) (radius * 14), radius / 2, radius / 3, radius / 2, 0.05);
	}

	private static void thud(ServerLevel level, Vec3 at, ItemStack load) {
		if (load.getItem() instanceof BlockItem block) {
			level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, block.getBlock().defaultBlockState()), at.x, at.y, at.z, 30, 0.4, 0.4, 0.4, 0.1);
		}
		level.playSound(null, at.x, at.y, at.z, SoundEvents.ANVIL_LAND, SoundSource.BLOCKS, 0.4F, 0.5F);
	}

	static void drop(ServerLevel level, Vec3 at, ItemStack load) {
		ItemEntity item = new ItemEntity(level, at.x, at.y, at.z, load);
		item.setDefaultPickUpDelay();
		level.addFreshEntity(item);
	}

	/** Placing by a shot: its gunner's doing, at the place it hit, which need not be the world they are in by now. */
	private static final class ShotPlace extends BlockPlaceContext {
		ShotPlace(ServerLevel level, ServerPlayer gunner, ItemStack load, BlockHitResult hit) {
			super(level, gunner, InteractionHand.MAIN_HAND, load, hit);
		}
	}

	/** Who a shot may touch, and in whose name. */
	record Harm(ServerLevel level, @Nullable Entity shot, @Nullable Entity by, Map<LivingEntity, Boolean> asked) {
		Harm(ServerLevel level, @Nullable Entity shot, @Nullable Entity by) {
			this(level, shot, by, new HashMap<>());
		}

		/** None of a mob's own side, no player their gunner could not hurt by hand, and none at all where nobody answers for the shot. */
		boolean may(Entity target) {
			if (!target.isAlive() || target.isSpectator()) return false;
			if (by instanceof Mob && by.isAlliedTo(target)) return false;
			// A villager only ever fires to defend: whoever else is in the way is neither hurt nor pushed about.
			if (by instanceof AbstractVillager && !(target instanceof Enemy)) return false;
			if (!(target instanceof ServerPlayer player)) return true;
			if (player.isCreative()) return false;
			return by instanceof ServerPlayer gunner ? gunner == player || player.canHarmPlayer(gunner) : by != null;
		}

		private DamageSource source() {
			var type = level.registryAccess().lookupOrThrow(Registries.DAMAGE_TYPE).getOrThrow(SHOT);
			return new DamageSource(type, shot != null ? shot : by, by);
		}

		/**
		 * Whether whoever guards it would let a blow of this shot's through. Asked once for each, and before anything is
		 * done to it: wool and honey deal no blow of their own, so nobody would hear of them otherwise.
		 */
		private boolean takes(LivingEntity target) {
			return asked.computeIfAbsent(target, who -> !who.isInvulnerableTo(level, source())
				&& ServerLivingEntityEvents.ALLOW_DAMAGE.invoker().allowDamage(who, source(), 1));
		}

		/** Whether it is pushed, chilled, lit or dressed: an armor stand shows what somebody put on it, where they put it. */
		boolean moves(LivingEntity target) {
			return !(target instanceof ArmorStand) && takes(target);
		}

		void hurt(Entity target, double damage) {
			if (damage > 0 && (!(target instanceof LivingEntity living) || takes(living))) target.hurtServer(level, source(), (float) damage);
		}

		void shove(LivingEntity target, Vec3 way, double strength) {
			if (strength <= 0 || !moves(target)) return;
			double held = 1 - target.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.KNOCKBACK_RESISTANCE);
			target.push(way.x * strength * held, (0.2 + Math.max(0, way.y)) * strength * held, way.z * strength * held);
			target.syncVelocity = true;
		}

		void burst(LivingEntity target, Effect.Burst burst) {
			if (!moves(target)) return;
			if (burst.freeze() > 0 && target.canFreeze()) {
				target.setTicksFrozen(Math.max(target.getTicksFrozen(), target.getTicksRequiredToFreeze() + (int) (burst.freeze() * 40)));
			}
			if (burst.burn() > 0) target.igniteForSeconds((float) burst.burn());
			for (Effect.Brew brew : burst.brews()) {
				Identifier id = Identifier.tryParse(brew.id());
				if (id == null) continue;
				BuiltInRegistries.MOB_EFFECT.get(id).ifPresent(effect ->
					target.addEffect(new MobEffectInstance(effect, (int) (brew.seconds() * 20), brew.level() - 1), by));
			}
		}

		/** The same rule for a blast, which would push a player it may not hurt, and sets its fires without asking anybody. */
		ExplosionDamageCalculator blast(boolean hurts, Predicate<BlockPos> mayLight) {
			Map<BlockPos, Boolean> lit = new HashMap<>();
			return new ExplosionDamageCalculator() {
				/** Air is only ever found by a blast to be set alight, and many times over. */
				@Override
				public boolean shouldBlockExplode(Explosion explosion, BlockGetter blocks, BlockPos pos, BlockState state, float power) {
					return !state.isAir() || lit.computeIfAbsent(pos.immutable(), mayLight::test);
				}

				@Override
				public boolean shouldDamageEntity(Explosion explosion, Entity entity) {
					return hurts && (!(entity instanceof LivingEntity living) || may(living) && takes(living));
				}

				@Override
				public float getKnockbackMultiplier(Entity entity) {
					return entity instanceof LivingEntity living && !(may(living) && moves(living)) ? 0 : 1;
				}
			};
		}
	}
}
