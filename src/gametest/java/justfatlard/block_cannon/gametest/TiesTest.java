package justfatlard.block_cannon.gametest;

import java.util.ArrayList;
import java.util.List;
import justfatlard.block_cannon.BlockCannon;
import justfatlard.pandorical.gametest.Smoke;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.loader.api.FabricLoader;

/** Cannons with the mods beside this one. Its first line says whether Big Boats was there to try. */
public final class TiesTest implements FabricClientGameTest {
	interface Checks {
		void check(String what, boolean held, String otherwise);
	}

	@Override
	public void runTest(ClientGameTestContext context) {
		if (!Smoke.full()) return;
		if (!FabricLoader.getInstance().isModLoaded("big-boats-justfatlard")) {
			System.out.println("NOT TRIED ties: Big Boats is not in this run");
			return;
		}
		System.out.println("ties: with Big Boats");
		List<String> failed = new ArrayList<>();
		int[] passed = {0};
		Smoke.run(context, BlockCannon.MOD_ID, session -> {
			failed.clear();
			passed[0] = 0;
			new AboardShip(session, (what, held, otherwise) -> {
				if (held) passed[0]++;
				else failed.add(what + " (" + otherwise + ")");
				System.out.println((held ? "PASS" : "FAIL") + " ties: " + what + (held ? "" : ": " + otherwise));
			}).run();
		});
		System.out.println("TIES " + passed[0] + " passed, " + failed.size() + " failed");
		if (passed[0] + failed.size() < 25) failed.add("only " + (passed[0] + failed.size()) + " checks ran");
		if (!failed.isEmpty()) throw new AssertionError("ties: " + String.join("; ", failed));
	}
}
