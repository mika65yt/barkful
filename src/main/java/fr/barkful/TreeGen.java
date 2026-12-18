package fr.barkful;

import java.util.List;
import java.util.Optional;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import net.fabricmc.api.ModInitializer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.Vec3i;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

/**
 * Places hand-built trees saved as structure files (data/barkful_trees/structure/*.nbt).
 * Each template is centred on its trunk: the trunk base is the middle column of the bottom layer.
 * The vanilla oak placed features are overridden (data/minecraft/worldgen/placed_feature) to use it.
 */
public class TreeGen implements ModInitializer {

    public record Config(List<Identifier> templates) implements FeatureConfiguration {
        public static final Codec<Config> CODEC = RecordCodecBuilder.create(i -> i.group(
                Identifier.CODEC.listOf().fieldOf("templates").forGetter(Config::templates)
        ).apply(i, Config::new));
    }

    public static class TemplateTreeFeature extends Feature<Config> {
        /** Minimum distance (blocks) to another trunk. */
        private static final int SPACE = 5;
        private static final Logger LOG = LoggerFactory.getLogger("barkful");
        private static int logged = 0;

        private static boolean reject(BlockPos pos, String why) {
            if (logged < 10) {
                logged++;
                LOG.info("[barkful] tree not placed at {}: {}", pos, why);
            }
            return false;
        }

        private static boolean isSoil(BlockState s) {
            return s.is(Blocks.GRASS_BLOCK) || s.is(Blocks.DIRT) || s.is(Blocks.COARSE_DIRT)
                    || s.is(Blocks.PODZOL) || s.is(Blocks.ROOTED_DIRT) || s.is(Blocks.MYCELIUM)
                    || s.is(Blocks.MOSS_BLOCK) || s.is(Blocks.MUD);
        }

        public TemplateTreeFeature(Codec<Config> codec) {
            super(codec);
        }

        @Override
        public boolean place(FeaturePlaceContext<Config> ctx) {
            WorldGenLevel level = ctx.level();
            RandomSource random = ctx.random();
            BlockPos origin = ctx.origin();
            if (!isSoil(level.getBlockState(origin.below()))) {
                return reject(origin, "ground is " + level.getBlockState(origin.below()));
            }
            // Solid, flat ground under the whole foot: no tree hanging over a cliff edge.
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    if (level.getBlockState(origin.offset(dx, -1, dz)).canBeReplaced()) {
                        return reject(origin, "foot not on solid ground");
                    }
                }
            }
            // Keep room around: no other trunk nearby, no other crown right above.
            for (int dx = -SPACE; dx <= SPACE; dx++) {
                for (int dz = -SPACE; dz <= SPACE; dz++) {
                    for (int dy = 0; dy <= 9; dy++) {
                        BlockPos p = origin.offset(dx, dy, dz);
                        if (level.getBlockState(p).is(BlockTags.LOGS)) {
                            return reject(origin, "log nearby at " + p);
                        }
                        if (Math.abs(dx) <= 2 && Math.abs(dz) <= 2 && dy >= 2
                                && level.getBlockState(p).is(BlockTags.LEAVES)) {
                            return reject(origin, "leaves above at " + p);
                        }
                    }
                }
            }
            List<Identifier> ids = ctx.config().templates();
            if (ids.isEmpty()) {
                return reject(origin, "no template in config");
            }
            Identifier id = ids.get(random.nextInt(ids.size()));
            Optional<StructureTemplate> found = level.getLevel().getStructureManager().get(id);
            if (found.isEmpty()) {
                return reject(origin, "structure file not found: " + id);
            }
            StructureTemplate template = found.get();
            Vec3i size = template.getSize();
            BlockPos pivot = new BlockPos(size.getX() / 2, 0, size.getZ() / 2);
            StructurePlaceSettings settings = new StructurePlaceSettings()
                    .setRotation(Rotation.getRandom(random))
                    .setRotationPivot(pivot)
                    .setRandom(random);
            BlockPos start = origin.subtract(pivot);
            boolean ok = template.placeInWorld(level, start, start, settings, random, Block.UPDATE_CLIENTS);
            if (!ok) {
                return reject(origin, "placeInWorld returned false for " + id + " size " + size);
            }
            return true;
        }
    }

    @Override
    public void onInitialize() {
        Registry.register(BuiltInRegistries.FEATURE, Barkful.id("template_tree"),
                new TemplateTreeFeature(Config.CODEC));
    }
}
