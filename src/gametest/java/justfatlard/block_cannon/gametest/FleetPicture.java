package justfatlard.block_cannon.gametest;

import java.util.List;
import justfatlard.big_boats.fleet.FleetBattle;
import justfatlard.block_cannon.CannonBlockEntity;
import justfatlard.pandorical.gametest.Pictures;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

/** The readme's picture of a fleet battle: a sloop's cannon fired at the other's, on open water. */
public final class FleetPicture implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		if (!Pictures.wanted() || !FabricLoader.getInstance().isModLoaded("big-boats-justfatlard") || !FabricLoader.getInstance().isModLoaded("pvp-dimensions-justfatlard")) return;
		Scene.take(context);
	}

	/** Apart, so a run without the two mods never looks for their classes. */
	private static final class Scene {
		static void take(ClientGameTestContext context) {
			try (var world = Pictures.world(context, 20261218L)) {
				var server = world.getServer();
				var connection = world.getConnection();
				connection.waitForChunksRender();
				Pictures.stage(context, server, Pictures.MORNING);
				BlockPos sea = server.computeOnServer(s -> {
					BlockPos found = Pictures.near(s.overworld(), connection.getServerPlayer().blockPosition(), "minecraft:ocean");
					if (found == null) throw new AssertionError("no ocean near the start of this seed");
					return new BlockPos(found.getX(), s.overworld().getSeaLevel(), found.getZ());
				});
				Pictures.look(server, Vec3.atCenterOf(sea).add(0, 12, 20), Vec3.atCenterOf(sea));
				Pictures.settle(context, connection);
				server.runOnServer(s -> {
					var run = new FleetFight.Arena(s.overworld(), sea);
					run.sea = true;
					run.out = 9;
					new FleetBattle().begin(run);
					if (run.ended != null) throw new AssertionError(run.ended);
					var guns = List.of(0, 1).stream().flatMap(team -> FleetBattle.shipOf(run, team).getDockedBlockPositions().stream()).map(s.overworld()::getBlockEntity)
						.filter(CannonBlockEntity.class::isInstance).map(CannonBlockEntity.class::cast).toList();
					for (CannonBlockEntity gun : guns) {
						boolean south = gun.getBlockPos().getZ() > sea.getZ();
						Vec3 to = Vec3.atCenterOf(FleetBattle.shipOf(run, south ? 1 : 0).getHelmBlockPos()).subtract(Vec3.atCenterOf(gun.getBlockPos()));
						boolean inner = Math.abs(gun.getBlockPos().getZ() - sea.getZ()) < 9;
						if (!inner) continue;
						gun.aim((float) Math.toDegrees(Math.atan2(-to.x, to.z)), -14);
						gun.setItem(0, new ItemStack(Items.GUNPOWDER, 4));
						gun.setItem(1, new ItemStack(south ? Items.IRON_BLOCK : Items.MAGMA_BLOCK));
					}
				});
				Vec3 middle = Vec3.atCenterOf(sea);
				Pictures.look(server, middle.add(15, 6, 15), middle.add(1, 1, 1));
				Pictures.settle(context, connection);
				server.runOnServer(s -> {
					for (BlockPos pos : BlockPos.betweenClosed(sea.offset(-20, -1, -20), sea.offset(20, 2, 20))) {
						if (s.overworld().getBlockEntity(pos) instanceof CannonBlockEntity gun) gun.light(connection.getServerPlayer());
					}
				});
				context.waitTicks(5);
				server.runCommand("tick freeze");
				server.runCommand("tick step 6");
				context.waitTicks(20);
				Pictures.shoot(context, connection, "fleet_battle");
				server.runCommand("tick unfreeze");
			}
		}
	}
}
