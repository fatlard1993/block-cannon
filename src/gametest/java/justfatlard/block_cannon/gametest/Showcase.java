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
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.SmithingTrimRecipe;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** The readme's pictures: cannons aimed every way, one of every wood, and shots on their way. */
public final class Showcase implements FabricClientGameTest {
	private static final long SEED = 20261218L;
	private static final String[] WOODS = {"spruce", "cherry", "warped", "dark_oak"};

	@Override
	public void runTest(ClientGameTestContext context) {
		if (!Pictures.wanted()) return;
		try (var world = Pictures.world(context, SEED)) {
			var server = world.getServer();
			var connection = world.getConnection();
			connection.waitForChunksRender();
			Pictures.stage(context, server, Pictures.MORNING);
			BlockPos lawn = server.computeOnServer(s -> {
				BlockPos flat = Pictures.flattest(s.overworld(), connection.getServerPlayer().blockPosition(), "minecraft:plains", 600, 24);
				if (flat == null) flat = Pictures.near(s.overworld(), connection.getServerPlayer().blockPosition(), "minecraft:plains");
				if (flat == null) throw new AssertionError("no plains near the start of this seed");
				return flat;
			});
			Pictures.look(server, Vec3.atBottomCenterOf(lawn).add(0, 8, 8), Vec3.atBottomCenterOf(lawn));
			Pictures.settle(context, connection);
			BlockPos at = server.computeOnServer(s -> {
				BlockPos ground = Pictures.dryGround(s.overworld(), lawn.getX(), lawn.getZ(), 8);
				if (ground == null) throw new AssertionError("no dry ground on the lawn");
				level(s.overworld(), ground);
				place(s.overworld(), ground.offset(-4, 0, 0), "spruce", -30, -10);
				return ground;
			});
			Vec3 middle = Vec3.atBottomCenterOf(at);
			Pictures.look(server, middle.add(-1.4, 0.1, 1.7), middle.add(-4, 0.8, 0.2));
			Pictures.settle(context, connection);
			Pictures.shoot(context, connection, "cannon");

			float[][] aims = {{-30, -10}, {20, -40}, {-15, -75}, {-55, 5}};
			server.runOnServer(s -> {
				for (int i = 1; i < aims.length; i++) place(s.overworld(), at.offset(i * 3 - 4, 0, 0), WOODS[i], aims[i][0], aims[i][1]);
			});
			Pictures.look(server, middle.add(3.5, 0.9, 6), middle.add(0.3, 0.8, 0));
			Pictures.settle(context, connection);
			Pictures.shoot(context, connection, "cannons");

			// One of every wood, each in another pattern and metal.
			server.runOnServer(s -> {
				level(s.overworld(), at);
				var patterns = s.registryAccess().lookupOrThrow(Registries.TRIM_PATTERN).listElements().toList();
				Item[] metals = {Items.GOLD_INGOT, Items.DIAMOND, Items.COPPER_INGOT, Items.EMERALD, Items.REDSTONE, Items.QUARTZ, Items.AMETHYST_SHARD};
				int n = 0;
				for (CannonBlock cannon : BlockCannon.cannons()) {
					CannonBlockEntity placed = place(s.overworld(), at.offset(n % 5 * 2 - 4, 0, n / 5 * -2), cannon.wood(), -40, -12);
					placed.applyComponentsFromItemStack(SmithingTrimRecipe.applyTrim(new ItemStack(cannon), new ItemStack(metals[n % metals.length]), patterns.get(n % patterns.size())));
					placed.aim(-40, -12);
					n++;
				}
			});
			Pictures.look(server, middle.add(3, 2.4, 4.5), middle.add(-0.2, 0.3, -1.2));
			Pictures.settle(context, connection);
			Pictures.shoot(context, connection, "trimmed");

			Item[] loads = {Items.TNT, Items.SLIME_BLOCK, Items.CARVED_PUMPKIN, Items.GLOWSTONE};
			server.runOnServer(s -> {
				level(s.overworld(), at);
				for (int i = 0; i < loads.length; i++) place(s.overworld(), at.offset(i * 3 - 4, 0, -5), WOODS[i], 0, -35);
			});
			Pictures.look(server, middle.add(11, 1, 5), middle.add(0, 3, -1.5));
			Pictures.settle(context, connection);
			server.runOnServer(s -> {
				for (int i = 0; i < loads.length; i++) {
					Shots.fire(s.overworld(), null, new ItemStack(loads[i]), 2 + i % 2, Vec3.atBottomCenterOf(at.offset(i * 3 - 4, 0, -5)).add(0, 0.8125, 0), 0, -35);
				}
			});
			context.waitTicks(6);
			// Taking a picture waits for the view to settle, and the shots would be down by then.
			server.runCommand("tick freeze");
			Pictures.shoot(context, connection, "shots");
			server.runCommand("tick unfreeze");
		}
	}

	private static CannonBlockEntity place(ServerLevel level, BlockPos pos, String wood, float yaw, float pitch) {
		level.setBlockAndUpdate(pos, BlockCannon.cannon(wood).defaultBlockState().setValue(CannonBlock.FACING, Direction.SOUTH));
		CannonBlockEntity cannon = (CannonBlockEntity) level.getBlockEntity(pos);
		cannon.aim(yaw, pitch);
		return cannon;
	}

	/** A level lawn with nothing on it. */
	private static void level(ServerLevel level, BlockPos middle) {
		Pictures.clearAround(level, middle, 20, 16);
		for (BlockPos pos : BlockPos.betweenClosed(middle.offset(-14, -4, -14), middle.offset(14, 10, 14))) {
			int up = pos.getY() - middle.getY();
			if (up < 0 && level.getBlockState(pos).isSolid() && up != -1) continue;
			Block block = up >= 0 ? Blocks.AIR : up == -1 ? Blocks.GRASS_BLOCK : Blocks.DIRT;
			level.setBlock(pos, block.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
		}
	}
}
