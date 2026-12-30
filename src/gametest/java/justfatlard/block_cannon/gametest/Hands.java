package justfatlard.block_cannon.gametest;

import java.util.concurrent.atomic.AtomicReference;
import justfatlard.pandorical.gametest.Smoke;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.PermissionSet;

/** The test's player. */
final class Hands {
	private Hands() {}

	/** A command given where the player stands, with an operator's rights, which the player of a test world has not got. */
	static void order(Smoke.Session game, String command) {
		game.onServer(server -> server.getCommands().performPrefixedCommand(
			game.player().createCommandSourceStack().withPermission(PermissionSet.ALL_PERMISSIONS), command));
	}

	/** The player, for code that is not on the server thread. */
	static ServerPlayer player(Smoke.Session game) {
		AtomicReference<ServerPlayer> out = new AtomicReference<>();
		game.onServer(server -> out.set(game.player()));
		return out.get();
	}
}
