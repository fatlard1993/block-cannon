package justfatlard.block_cannon.gametest;

import java.util.ArrayList;
import java.util.List;
import justfatlard.block_cannon.BlockCannon;
import justfatlard.pandorical.gametest.Smoke;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.loader.api.FabricLoader;

/** Cannons in the fleet battle, where Big Boats and PvP Dimensions are both in the game to play it. */
public final class FleetTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		if (!Smoke.full()) return;
		if (!FabricLoader.getInstance().isModLoaded("big-boats-justfatlard") || !FabricLoader.getInstance().isModLoaded("pvp-dimensions-justfatlard")) {
			System.out.println("NOT TRIED fleet: Big Boats and PvP Dimensions are not both in this run");
			return;
		}
		List<String> failed = new ArrayList<>();
		int[] ran = {0};
		Smoke.run(context, BlockCannon.MOD_ID, session -> {
			failed.clear();
			ran[0] = 0;
			new FleetFight(session, (what, held, otherwise) -> {
				ran[0]++;
				if (!held) failed.add(what + " (" + otherwise + ")");
				System.out.println((held ? "PASS" : "FAIL") + " fleet: " + what + (held ? "" : ": " + otherwise));
			}).run();
		});
		if (ran[0] < 20) failed.add("only " + ran[0] + " checks ran");
		if (!failed.isEmpty()) throw new AssertionError("fleet: " + String.join("; ", failed));
	}
}
