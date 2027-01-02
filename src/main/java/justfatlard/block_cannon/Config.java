package justfatlard.block_cannon;

import justfatlard.pandorical.api.PandoricalApi;
import justfatlard.pandorical.api.config.ConfigFile;
import justfatlard.pandorical.api.config.Entry;
import justfatlard.pandorical.api.config.Range;

/** The server's settings, on this mod's page of the mod menu for ops, and in {@code config/block-cannon-justfatlard.json}. */
public final class Config {
	@Entry(label = "Shots change blocks", description = "Off, nothing a cannon fires breaks, burns or places a block: what is fired drops where it lands")
	public boolean shotsChangeBlocks = true;

	@Entry(label = "Shots in the air", description = "How many may be flying at once, on the whole server")
	@Range(min = 1, max = 256, step = 1)
	public int shotsInTheAir = 48;

	@Entry(label = "Cannons in shipwrecks", description = "Some shipwrecks in newly made land have a cannon or two aboard")
	public boolean cannonsInWrecks = true;

	@Entry(label = "Landing mark", description = "Whoever has hold of a packed cannon sees a mark where its shot will come down. Nobody else does")
	public boolean landingMark = true;

	private static ConfigFile<Config> file;

	static void register() {
		file = PandoricalApi.config(BlockCannon.MOD_ID, "Block Cannon", Config.class);
	}

	public static Config get() {
		return file.get();
	}
}
