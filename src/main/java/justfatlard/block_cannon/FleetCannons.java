package justfatlard.block_cannon;

import java.util.List;
import java.util.Map;
import justfatlard.big_boats.fleet.Broadside;
import justfatlard.big_boats.fleet.FleetFitting;
import justfatlard.big_boats.fleet.Hulls;
import justfatlard.pvp_dimensions.api.GameRun;
import justfatlard.pvp_dimensions.api.Setting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Cannons in Big Boats' fleet battle: at the rails of both ships, with powder and iron for every sailor.
 * Made by Big Boats itself, by the {@code big-boats-fleet-battle} entrypoint, and only where a battle can
 * be fought; nothing else here names it.
 */
public final class FleetCannons implements FleetFitting, Targets {
	public static final Setting.Toggle CANNONS = new Setting.Toggle("big-boats-justfatlard:block_cannon_cannons", "Cannons",
		"Cannons at both ships' rails, and gunpowder and iron blocks for every sailor", true);

	static final int POWDER = 32;
	static final int IRON = 6;
	/** How much of what a hit costs a creature it takes from a helm: iron at a middling charge, three of its twenty. */
	private static final double HELM_SHARE = 0.25;
	private static final double KINDLES = 1;

	public FleetCannons() {
		Targets.Answering.now = this;
	}

	@Override
	public List<Setting> settings() {
		return List.of(CANNONS);
	}

	/** In the rail and firing over the water: one a side on a sloop, two on a ship, clear of helm and masts. */
	@Override
	public void fitOut(GameRun run, Hulls.Kind kind, Direction ahead, Map<BlockPos, BlockState> hull) {
		if (!run.toggle(CANNONS)) return;
		for (int along : kind == Hulls.Kind.LARGE ? new int[] {2, 6} : new int[] {2}) {
			for (Direction out : List.of(ahead.getClockWise(), ahead.getCounterClockWise())) {
				hull.replace(BlockPos.ZERO.relative(ahead, along).relative(out, kind.beam()),
					BlockCannon.cannon("spruce").defaultBlockState().setValue(CannonBlock.FACING, out));
			}
		}
	}

	@Override
	public void equip(GameRun run, ServerPlayer player) {
		if (!run.toggle(CANNONS)) return;
		player.getInventory().add(new ItemStack(Items.GUNPOWDER, POWDER));
		player.getInventory().add(new ItemStack(Items.IRON_BLOCK, IRON));
	}

	@Override
	public void landed(ServerLevel level, ServerPlayer gunner, HitResult hit, Effect effect, double damage, int powder, boolean blew, boolean changes) {
		Vec3 at = hit.getLocation();
		if (changes) effect.burst().filter(Effect.Burst::douse).ifPresent(burst -> Broadside.douse(level, at, burst.radius()));
		boolean bang = blew && effect.blast().get().hurts();
		// Whoever's ship is near, as with TNT: the rest is aimed, and only ever hurts the enemy's.
		if (bang && changes) Broadside.blast(level, at);
		Broadside ship = hit instanceof BlockHitResult struck ? Broadside.on(level, struck.getBlockPos(), at, gunner)
			: hit instanceof EntityHitResult pilot ? Broadside.on(level, pilot.getEntity(), at, gunner) : null;
		if (ship == null) return;
		if (ship.helm() && !bang) ship.weaken((int) Math.round(damage * HELM_SHARE));
		if (!changes) return;
		if (blew && !bang && effect.blast().get().breaks()) ship.hole(effect.blast().get().radius(powder));
		if (effect.burst().filter(burst -> burst.burn() > 0).isPresent()) ship.kindle(KINDLES);
	}
}
