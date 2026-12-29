package justfatlard.block_cannon.gametest;

import justfatlard.block_cannon.BlockCannon;
import justfatlard.block_cannon.CannonBlock;
import justfatlard.block_cannon.CannonBlockEntity;
import justfatlard.block_cannon.Shots;
import justfatlard.pandorical.gametest.Pictures;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

/** The readme's pictures: cannons aimed every way, and a shot on its way to a wall. */
public final class Showcase implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		if (!Pictures.wanted()) return;
		try (var world = Pictures.world(context, 20261229L)) {
			var server = world.getServer();
			var connection = world.getConnection();
			connection.waitForChunksRender();
			Pictures.stage(context, server, Pictures.MORNING);
			BlockPos at = server.computeOnServer(s -> {
				BlockPos ground = Pictures.dryGround(s.overworld(), connection.getServerPlayer().getBlockX(), connection.getServerPlayer().getBlockZ(), 200);
				Pictures.clearAround(s.overworld(), ground, 14, 12);
				float[][] aims = {{-30, -10}, {50, -40}, {0, -85}, {-70, 20}};
				for (int i = 0; i < aims.length; i++) {
					BlockPos pos = ground.offset(i * 3 - 4, 0, 0);
					s.overworld().setBlockAndUpdate(pos, BlockCannon.CANNON.defaultBlockState().setValue(CannonBlock.FACING, Direction.SOUTH));
					((CannonBlockEntity) s.overworld().getBlockEntity(pos)).aim(aims[i][0], aims[i][1]);
				}
				return ground;
			});
			Vec3 middle = Vec3.atBottomCenterOf(at);
			Pictures.look(server, middle.add(4, 3, 7), middle.add(0, 0.7, 0));
			Pictures.settle(context, connection);
			Pictures.shoot(context, connection, "cannons");
			Pictures.look(server, middle.add(-2.2, 2, 3.2), middle.add(-4, 0.8, 0));
			Pictures.settle(context, connection);
			Pictures.shoot(context, connection, "cannon");

			Item[] loads = {Items.TNT, Items.SLIME_BLOCK, Items.CARVED_PUMPKIN, Items.GLOWSTONE};
			Pictures.look(server, middle.add(9, 3, 9), middle.add(0, 2.5, 4));
			Pictures.settle(context, connection);
			server.runOnServer(s -> {
				for (int i = 0; i < loads.length; i++) {
					Shots.fire(s.overworld(), null, new ItemStack(loads[i]), 2 + i / 2, Vec3.atBottomCenterOf(at.offset(i * 3 - 4, 0, 0)).add(0, 0.8125, 0), 0, -50);
				}
			});
			context.waitTicks(7);
			Pictures.frame(context, connection, "shots");
		}
	}
}
