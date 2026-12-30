package justfatlard.block_cannon;

import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.material.Fluids;

/**
 * Cannons in shipwrecks. The game's wrecks have a gap in each rail amidships, and that is where they
 * stand; in one whose deck has gone, a cannon lies in the hold it fell into. They go in as the wreck
 * is first built and at no other time.
 */
public final class Wrecks {
	private Wrecks() {}

	/** A place in a wreck as the game's own file has it, and the way out over her side. */
	record Spot(int x, int y, int z, Direction out) {
		BlockPos at() {
			return new BlockPos(x, y, z);
		}
	}

	private static final int DECK = 5;

	/** By the wreck's file. One lying on her side or upside down has long since dropped hers. */
	static final Map<String, List<Spot>> SPOTS = Map.of(
		"rightsideup_full", abeam(14),
		"with_mast", abeam(14),
		"rightsideup_fronthalf", abeam(14),
		"rightsideup_fronthalf_degraded", abeam(14),
		"rightsideup_backhalf", abeam(3),
		"with_mast_degraded", List.of(new Spot(1, DECK, 14, Direction.WEST)),
		"rightsideup_backhalf_degraded", List.of(new Spot(7, DECK, 3, Direction.EAST)),
		"rightsideup_full_degraded", List.of(new Spot(4, 2, 13, Direction.WEST)));

	private static List<Spot> abeam(int z) {
		return List.of(new Spot(1, DECK, z, Direction.WEST), new Spot(7, DECK, z, Direction.EAST));
	}

	/**
	 * Arms a wreck where it is being built, one chunk of it at a time.
	 *
	 * @param here the ground this call may build on
	 */
	public static void arm(WorldGenLevel level, String template, BlockPos origin, StructurePlaceSettings settings, BoundingBox here) {
		if (!Config.get().cannonsInWrecks) return;
		List<Spot> spots = SPOTS.get(template.substring(template.lastIndexOf('/') + 1));
		if (spots == null) return;
		// Asked again for every chunk she reaches into, so the answer hangs on where she is and nothing else.
		RandomSource random = RandomSource.create(level.getSeed() ^ BlockPos.asLong(origin.getX(), 0, origin.getZ()));
		if (random.nextBoolean()) return;
		List<Item> stillInThem = List.of(Items.COBBLESTONE, Items.STONE, Items.GRAVEL, Items.IRON_BLOCK);
		int kept = random.nextInt(spots.size() + 1);
		for (int i = 0; i < spots.size(); i++) {
			int powder = random.nextInt(4);
			Item load = random.nextBoolean() ? stillInThem.get(random.nextInt(stillInThem.size())) : Items.AIR;
			// Of two, both are there as often as either one alone.
			if (spots.size() == 2 && kept != 2 && kept != i) continue;
			Spot spot = spots.get(i);
			BlockPos at = StructureTemplate.calculateRelativePosition(settings, spot.at()).offset(origin);
			if (here.isInside(at)) stand(level, at, settings.getRotation().rotate(spot.out()), powder, load);
		}
	}

	private static void stand(WorldGenLevel level, BlockPos at, Direction out, int powder, Item load) {
		String floor = BuiltInRegistries.BLOCK.getKey(level.getBlockState(at.below()).getBlock()).getPath();
		String wood = floor.replaceFirst("_(planks|slab)$", "");
		if (floor.endsWith("_slab")) {
			// A cannon on half a plank would hang over it.
			Block whole = BuiltInRegistries.BLOCK.getValue(Identifier.withDefaultNamespace(wood + "_planks"));
			level.setBlock(at.below(), whole.defaultBlockState(), Block.UPDATE_CLIENTS);
		}
		BlockState cannon = BlockCannon.cannon(wood).defaultBlockState().setValue(CannonBlock.FACING, out)
			.setValue(BlockStateProperties.WATERLOGGED, level.getFluidState(at).is(Fluids.WATER));
		level.setBlock(at, cannon, Block.UPDATE_CLIENTS);
		if (!(level.getBlockEntity(at) instanceof CannonBlockEntity standing)) return;
		if (powder > 0) standing.setItem(0, new ItemStack(Items.GUNPOWDER, powder));
		if (load != Items.AIR) standing.setItem(1, new ItemStack(load));
	}
}
