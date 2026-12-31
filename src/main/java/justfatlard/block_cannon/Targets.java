package justfatlard.block_cannon;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.HitResult;
import org.jspecify.annotations.Nullable;

/** What a shot does to a ship it may hurt. There are none but in a fleet battle, and nobody answers here until one can be fought. */
interface Targets {
	/**
	 * A gunner's shot has come down, and gone off if it was going to.
	 *
	 * @param blew whether its blast went off
	 * @param changes whether this gunner's shots may change blocks
	 */
	void landed(ServerLevel level, ServerPlayer gunner, HitResult hit, Effect effect, double damage, int powder, boolean blew, boolean changes);

	/** Apart from everything else, so it can be set before this mod has made its blocks. */
	final class Answering {
		private Answering() {}

		static @Nullable Targets now;
	}
}
