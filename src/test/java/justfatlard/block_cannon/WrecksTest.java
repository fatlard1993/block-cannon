package justfatlard.block_cannon;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import org.junit.jupiter.api.Test;

/** Where cannons stand in the game's own shipwreck files, so a game update that moves a deck is noticed here. */
class WrecksTest {
	@Test
	void everyCannonStandsOnWoodInAnEmptyPlace() throws IOException {
		assertEquals(8, Wrecks.SPOTS.size());
		for (var wreck : Wrecks.SPOTS.entrySet()) {
			Map<BlockPos, String> blocks = blocks(wreck.getKey());
			for (Wrecks.Spot spot : wreck.getValue()) {
				String where = wreck.getKey() + " " + spot;
				String floor = blocks.getOrDefault(spot.at().below(), "nothing");
				assertTrue(floor.endsWith("_planks") || floor.endsWith("_slab"), where + " stands on " + floor);
				assertEquals("nothing", blocks.getOrDefault(spot.at(), "nothing"), where);
				assertEquals("nothing", blocks.getOrDefault(spot.at().above(), "nothing"), where + " overhead");
			}
		}
	}

	@Test
	void everyCannonOnDeckHasAClearWayOutOverTheSide() throws IOException {
		for (var wreck : Wrecks.SPOTS.entrySet()) {
			Map<BlockPos, String> blocks = blocks(wreck.getKey());
			for (Wrecks.Spot spot : wreck.getValue()) {
				// One in the hold has a hull round it.
				if (spot.y() == 2) continue;
				for (int out = 1; out < 9; out++) {
					assertEquals("nothing", blocks.getOrDefault(spot.at().relative(spot.out(), out), "nothing"), wreck.getKey() + " " + spot + ", " + out + " out");
				}
				assertEquals(spot.x() < 4 ? Direction.WEST : Direction.EAST, spot.out(), wreck.getKey() + " " + spot + " points inboard");
			}
		}
	}

	private static Map<BlockPos, String> blocks(String wreck) throws IOException {
		CompoundTag file;
		try (InputStream in = NbtIo.class.getResourceAsStream("/data/minecraft/structure/shipwreck/" + wreck + ".nbt")) {
			assertNotNull(in, wreck);
			file = NbtIo.readCompressed(in, NbtAccounter.unlimitedHeap());
		}
		ListTag kinds = file.getListOrEmpty("palettes").getListOrEmpty(0);
		Map<BlockPos, String> blocks = new HashMap<>();
		for (CompoundTag block : file.getListOrEmpty("blocks").compoundStream().toList()) {
			ListTag at = block.getListOrEmpty("pos");
			String kind = kinds.getCompoundOrEmpty(block.getIntOr("state", 0)).getStringOr("id", "?");
			if (!kind.equals("minecraft:air")) blocks.put(new BlockPos(at.getIntOr(0, 0), at.getIntOr(1, 0), at.getIntOr(2, 0)), kind);
		}
		return blocks;
	}
}
