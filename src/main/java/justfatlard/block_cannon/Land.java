package justfatlard.block_cannon;

import net.minecraft.core.Position;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;

/**
 * Whether land is there to be read. The game's own {@code hasChunkAt} and {@code isLoaded} say yes from the
 * moment a chunk is asked for, and reading a block of it then holds the whole server until it is made.
 */
public final class Land {
	private Land() {}

	/** Every chunk within this many blocks of a place is finished. */
	public static boolean ready(ServerLevel level, Position at, double around) {
		return ready(level, at, at, around);
	}

	/** Every chunk under the box between two places, and this many blocks round it, is finished. */
	public static boolean ready(ServerLevel level, Position from, Position to, double around) {
		int west = Mth.floor(Math.min(from.x(), to.x()) - around) >> 4;
		int east = Mth.floor(Math.max(from.x(), to.x()) + around) >> 4;
		int north = Mth.floor(Math.min(from.z(), to.z()) - around) >> 4;
		int south = Mth.floor(Math.max(from.z(), to.z()) + around) >> 4;
		for (int x = west; x <= east; x++) {
			for (int z = north; z <= south; z++) {
				if (level.getChunkSource().getChunkNow(x, z) == null) return false;
			}
		}
		return true;
	}
}
