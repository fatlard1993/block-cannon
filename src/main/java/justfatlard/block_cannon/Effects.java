package justfatlard.block_cannon;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import java.io.Reader;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import net.fabricmc.fabric.api.resource.v1.ResourceLoader;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;

/** Every effect this mod, another mod or a data pack ships a file for. */
public final class Effects implements ResourceManagerReloadListener {
	private Effects() {}

	private static final String FOLDER = "cannon_effect";
	private static volatile List<Effect> loaded = List.of();

	static void register() {
		ResourceLoader.get(PackType.SERVER_DATA).registerReloadListener(BlockCannon.id(FOLDER), new Effects());
	}

	/** What this load does; {@link Effect#PLAIN} for a block nobody wrote a file for. */
	public static Effect of(ItemStack load) {
		Set<String> tags = new HashSet<>();
		load.tags().forEach(tag -> tags.add(tag.location().toString()));
		if (load.getItem() instanceof BlockItem block) {
			block.getBlock().defaultBlockState().tags().forEach(tag -> tags.add(tag.location().toString()));
		}
		return Effect.pick(loaded, BuiltInRegistries.ITEM.getKey(load.getItem()).toString(), tags);
	}

	@Override
	public void onResourceManagerReload(ResourceManager manager) {
		Map<Identifier, Effect> read = new TreeMap<>();
		for (Map.Entry<Identifier, Resource> entry : manager.listResources(FOLDER, file -> file.getPath().endsWith(".json")).entrySet()) {
			try (Reader reader = entry.getValue().openAsReader()) {
				read.put(entry.getKey(), Effect.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseReader(reader)).getOrThrow());
			} catch (Exception e) {
				BlockCannon.LOGGER.warn("Cannon effect {} is left out: {}", entry.getKey(), e.getMessage());
			}
		}
		loaded = List.copyOf(read.values());
	}
}
