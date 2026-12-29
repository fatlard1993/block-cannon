package justfatlard.block_cannon;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import justfatlard.pandorical.api.BlockRegistration;
import justfatlard.pandorical.api.ContentApi;
import justfatlard.pandorical.api.EntityRegistration;
import justfatlard.pandorical.api.ItemRegistration;
import justfatlard.pandorical.api.PandoricalApi;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.sounds.BlockSoundSets;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class BlockCannon implements ModInitializer {
	public static final String MOD_ID = "block-cannon-justfatlard";
	static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(MOD_ID, path);
	}

	/** A cannon on each of vanilla's planks, in the planks' own order; {@code generate_cannons.py} makes what each looks like. */
	private static final Map<String, CannonBlock> CANNONS = new LinkedHashMap<>();
	static {
		for (String wood : List.of("oak", "spruce", "birch", "jungle", "acacia", "dark_oak", "pale_oak", "crimson", "warped", "mangrove", "bamboo", "cherry", "poplar")) {
			CANNONS.put(wood, new CannonBlock(wood, BlockBehaviour.Properties.of()
				.mapColor(MapColor.METAL).strength(3.0F, 6.0F).noOcclusion().sound(BlockSoundSets.METAL)
				.setId(ResourceKey.create(Registries.BLOCK, id(wood + "_block_cannon")))));
		}
	}

	/** The cannon on one kind of plank, named as vanilla names it: {@code dark_oak}. Spruce for a wood there is none of. */
	public static CannonBlock cannon(String wood) {
		return CANNONS.getOrDefault(wood, CANNONS.get("spruce"));
	}

	public static Collection<CannonBlock> cannons() {
		return Collections.unmodifiableCollection(CANNONS.values());
	}

	public static final BlockEntityType<CannonBlockEntity> CANNON_ENTITY =
		FabricBlockEntityTypeBuilder.create(CannonBlockEntity::new, CANNONS.values().toArray(Block[]::new)).build();

	/** Drawn on every client as a thrown snowball is, with what was fired riding it at its full size. */
	public static final EntityType<CannonShot> SHOT = EntityType.Builder.<CannonShot>of(CannonShot::new, MobCategory.MISC)
		.sized(EntityTypes.SNOWBALL.getWidth(), EntityTypes.SNOWBALL.getHeight())
		.clientTrackingRange(10).updateInterval(10)
		.build(ResourceKey.create(Registries.ENTITY_TYPE, id("shot")));

	@Override
	public void onInitialize() {
		ContentApi content = PandoricalApi.content();
		CANNONS.forEach((wood, cannon) -> {
			Identifier id = id(wood + "_block_cannon");
			Registry.register(BuiltInRegistries.BLOCK, id, cannon);
			Registry.register(BuiltInRegistries.ITEM, id, new BlockItem(cannon, new Item.Properties().useBlockDescriptionPrefix()
				.setId(ResourceKey.create(Registries.ITEM, id))));
			content.registerBlock(id.toString(), new BlockRegistration()
				.baseBlock("minecraft:iron_block").strength(3.0F).requiresCorrectTool(false).interactive());
			content.registerItem(id.toString(), new ItemRegistration());
		});
		Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE, id("block_cannon"), CANNON_ENTITY);
		Registry.register(BuiltInRegistries.ENTITY_TYPE, id("shot"), SHOT);

		content.registerEntity(SHOT, new EntityRegistration().base(EntityTypes.SNOWBALL).vanillaFallback());
		content.registerModAssets(MOD_ID);

		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.REDSTONE_BLOCKS)
			.register(output -> output.insertAfter(Items.DROPPER, cannon("spruce")));
		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.FUNCTIONAL_BLOCKS)
			.register(output -> output.insertAfter(Items.DAMAGED_ANVIL, CANNONS.values().toArray(ItemLike[]::new)));

		Config.register();
		Effects.register();
		Crew.register();
		Shots.register();
	}
}
