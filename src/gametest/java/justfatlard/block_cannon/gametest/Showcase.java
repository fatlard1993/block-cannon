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
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.SmithingTrimRecipe;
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
				String[] woods = {"spruce", "cherry", "warped", "dark_oak"};
				for (int i = 0; i < aims.length; i++) {
					BlockPos pos = ground.offset(i * 3 - 4, 0, 0);
					s.overworld().setBlockAndUpdate(pos, BlockCannon.cannon(woods[i]).defaultBlockState().setValue(CannonBlock.FACING, Direction.SOUTH));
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

			// One of every wood, each in another pattern and metal.
			server.runOnServer(s -> {
				Pictures.clearAround(s.overworld(), at, 14, 12);
				var patterns = s.registryAccess().lookupOrThrow(Registries.TRIM_PATTERN).listElements().toList();
				Item[] metals = {Items.GOLD_INGOT, Items.DIAMOND, Items.COPPER_INGOT, Items.EMERALD, Items.REDSTONE, Items.QUARTZ, Items.AMETHYST_SHARD};
				int n = 0;
				for (CannonBlock cannon : BlockCannon.cannons()) {
					BlockPos pos = at.offset(n % 5 * 2 - 4, 0, n / 5 * -2);
					s.overworld().setBlockAndUpdate(pos, cannon.defaultBlockState().setValue(CannonBlock.FACING, Direction.SOUTH));
					CannonBlockEntity placed = (CannonBlockEntity) s.overworld().getBlockEntity(pos);
					placed.applyComponentsFromItemStack(SmithingTrimRecipe.applyTrim(new ItemStack(cannon), new ItemStack(metals[n % metals.length]), patterns.get(n % patterns.size())));
					placed.aim(-40, -12);
					n++;
				}
			});
			Pictures.look(server, middle.add(3, 3.6, 5), middle.add(0, 0.2, -1.5));
			Pictures.settle(context, connection);
			Pictures.shoot(context, connection, "trimmed");
			server.runOnServer(s -> Pictures.clearAround(s.overworld(), at, 14, 12));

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
