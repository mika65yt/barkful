package fr.barkful;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.registry.FlammableBlockRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;

public class Barkful implements ModInitializer {
    public static final String MOD_ID = "barkful";

    private static final List<Item> TAB_ITEMS = new ArrayList<>();
    private static final List<Item> LAYER_ITEMS = new ArrayList<>();

    @Override
    public void onInitialize() {
        FlammableBlockRegistry flammable = FlammableBlockRegistry.getDefaultInstance();

        for (Woods.Wood wood : Woods.ALL) {
            Block base = wood.base();
            Block slab = register(wood.name() + "_slab", SlabBlock::new, base);
            Block stairs = register(wood.name() + "_stairs",
                    props -> new StairBlock(base.defaultBlockState(), props), base);
            Block fence = register(wood.name() + "_fence", FenceBlock::new, base);
            Block layer = register(wood.name() + "_layer", LayerBlock::new, base);

            if (wood.flammable()) {
                // Same values as vanilla planks, slabs, stairs and fences.
                flammable.add(slab, 5, 20);
                flammable.add(stairs, 5, 20);
                flammable.add(fence, 5, 20);
                flammable.add(layer, 5, 20);
            }
        }

        // Layers (floor or ceiling, 1 to 8) for every simple full-cube vanilla block.
        for (Layers.Entry layer : Layers.ALL) {
            registerLayer(layer.name() + "_layer", layer.base());
        }

        ResourceKey<CreativeModeTab> tabKey = ResourceKey.create(Registries.CREATIVE_MODE_TAB, id(MOD_ID));
        Registry.register(BuiltInRegistries.CREATIVE_MODE_TAB, tabKey,
                CreativeModeTab.builder(CreativeModeTab.Row.TOP, 0)
                        .title(Component.translatable("itemGroup." + MOD_ID))
                        .icon(() -> new ItemStack(TAB_ITEMS.get(1)))
                        .displayItems((params, output) -> TAB_ITEMS.forEach(output::accept))
                        .build());

        ResourceKey<CreativeModeTab> layersKey = ResourceKey.create(Registries.CREATIVE_MODE_TAB, id("layers"));
        Registry.register(BuiltInRegistries.CREATIVE_MODE_TAB, layersKey,
                CreativeModeTab.builder(CreativeModeTab.Row.TOP, 1)
                        .title(Component.translatable("itemGroup." + MOD_ID + ".layers"))
                        .icon(() -> new ItemStack(LAYER_ITEMS.get(0)))
                        .displayItems((params, output) -> LAYER_ITEMS.forEach(output::accept))
                        .build());
    }

    private static void registerLayer(String name, Block base) {
        Identifier id = id(name);
        ResourceKey<Block> blockKey = ResourceKey.create(Registries.BLOCK, id);
        // Copy everything from the base block, except what depends on its own block state
        // properties (map colour, light level), which our layer blocks don't have.
        int light = base.defaultBlockState().getLightEmission();
        Block block = new LayerBlock(BlockBehaviour.Properties.ofFullCopy(base)
                .mapColor(base.defaultMapColor())
                .lightLevel(state -> light)
                .setId(blockKey), base);
        Registry.register(BuiltInRegistries.BLOCK, blockKey, block);

        ResourceKey<Item> itemKey = ResourceKey.create(Registries.ITEM, id);
        Item item = new BlockItem(block, new Item.Properties().setId(itemKey)
                .component(DataComponents.ITEM_NAME,
                        Component.translatable("block." + MOD_ID + ".layer_of", base.getName())));
        Registry.register(BuiltInRegistries.ITEM, itemKey, item);
        LAYER_ITEMS.add(item);
    }

    private static Block register(String name, Function<BlockBehaviour.Properties, Block> factory, Block copyOf) {
        Identifier id = id(name);
        ResourceKey<Block> blockKey = ResourceKey.create(Registries.BLOCK, id);
        // Wood blocks pick their map colour from their "axis" property, which our blocks
        // don't have, so use a fixed colour instead.
        Block block = factory.apply(BlockBehaviour.Properties.ofFullCopy(copyOf)
                .mapColor(copyOf.defaultMapColor())
                .setId(blockKey));
        Registry.register(BuiltInRegistries.BLOCK, blockKey, block);

        ResourceKey<Item> itemKey = ResourceKey.create(Registries.ITEM, id);
        Item item = new BlockItem(block, new Item.Properties().setId(itemKey).useBlockDescriptionPrefix());
        Registry.register(BuiltInRegistries.ITEM, itemKey, item);
        TAB_ITEMS.add(item);
        return block;
    }

    public static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(MOD_ID, path);
    }
}
