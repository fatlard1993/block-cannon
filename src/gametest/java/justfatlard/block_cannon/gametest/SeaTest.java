package justfatlard.block_cannon.gametest;

import java.util.ArrayList;
import java.util.List;
import justfatlard.block_cannon.BlockCannon;
import justfatlard.pandorical.gametest.Smoke;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.loader.api.FabricLoader;

/** A cannon on a ship at full sail, where Big Boats is in the game. */
public final class SeaTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		if (!Smoke.full()) return;
		if (!FabricLoader.getInstance().isModLoaded("big-boats-justfatlard")) {
			System.out.println("NOT TRIED sea: Big Boats is not in this run");
			return;
		}
		List<String> failed = new ArrayList<>();
		int[] ran = {0};
		Smoke.run(context, BlockCannon.MOD_ID, session -> new FullSail(session, (what, held, otherwise) -> {
			ran[0]++;
			if (!held) failed.add(what + " (" + otherwise + ")");
			System.out.println((held ? "PASS" : "FAIL") + " sea: " + what + (held ? "" : ": " + otherwise));
		}).run());
		if (ran[0] < 10) failed.add("only " + ran[0] + " checks ran");
		if (!failed.isEmpty()) throw new AssertionError("sea: " + String.join("; ", failed));
	}
}
