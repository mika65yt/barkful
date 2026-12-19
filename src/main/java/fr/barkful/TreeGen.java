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

    /**
     * templates: structure files to pick from.
     * spacing: minimum distance (blocks) to another trunk; 0 disables it (villages).
     */
    public record Config(List<Identifier> templates, int spacing) implements FeatureConfiguration {
        public static final Codec<Config> CODEC = RecordCodecBuilder.create(i -> i.group(
                Identifier.CODEC.listOf().fieldOf("templates").forGetter(Config::templates),
                Codec.INT.optionalFieldOf("spacing", 5).forGetter(Config::spacing)
        ).apply(i, Config::new));
    }

    public static class TemplateTreeFeature extends Feature<Config> {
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
            // Mostly flat ground under the foot: at most 2 of the 8 blocks around the trunk
            // may be missing (gentle slopes and terrace edges are fine, cliff edges are not).
            int holes = 0;
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    if (level.getBlockState(origin.offset(dx, -1, dz)).canBeReplaced()) {
                        holes++;
                    }
                }
            }
            if (holes > 2) {
                return reject(origin, "foot not on solid ground");
            }
            // Keep room around: no other trunk nearby, no other crown right above.
            // Irregular spacing: from (spacing - 2) to (spacing + 1) blocks, so crowns touch in
            // some places and leave real gaps in others.
            int space = ctx.config().spacing() <= 0 ? 0
                    : Math.max(1, ctx.config().spacing() - 3 + random.nextInt(4));
            for (int dx = -space; dx <= space; dx++) {
                for (int dz = -space; dz <= space; dz++) {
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
            // Never cut into anything: houses, rocks or another trunk inside the crown stop the
            // tree. Air, plants, snow, water and leaves may be overwritten. Tolerated: a few
            // terrain blocks low down (terrace steps) and the branch tips of a neighbour at the
            // outer edge of the crown, where both crowns simply merge.
            int r = (Math.max(size.getX(), size.getZ()) + 1) / 2;
            int terrain = 0;
            for (int dy = 2; dy < size.getY(); dy++) {
                for (int dx = -r; dx <= r; dx++) {
                    for (int dz = -r; dz <= r; dz++) {
                        BlockPos p = origin.offset(dx, dy, dz);
                        BlockState s = level.getBlockState(p);
                        if (s.isAir() || s.canBeReplaced() || s.is(BlockTags.LEAVES)) {
                            continue;
                        }
                        boolean outer = Math.max(Math.abs(dx), Math.abs(dz)) >= r - 1;
                        if (s.is(BlockTags.LOGS) && outer && dy >= 4) {
                            continue;
                        }
                        if (dy <= 4 && (isSoil(s) || s.is(BlockTags.BASE_STONE_OVERWORLD)) && ++terrain <= 6) {
                            continue;
                        }
                        return reject(origin, "blocked by " + s.getBlock() + " at " + p);
                    }
                }
            }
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
            if (ctx.config().spacing() > 0) {
                undergrowth(level, random, origin, Math.min(4, r));
            }
            return true;
        }

        /** Leaf litter, grass, ferns and bushes scattered on the ground around the trunk. */
        private static void undergrowth(WorldGenLevel level, RandomSource random, BlockPos origin, int r) {
            int tries = 10 + random.nextInt(8);
            for (int i = 0; i < tries; i++) {
                int dx = random.nextInt(2 * r + 1) - r;
                int dz = random.nextInt(2 * r + 1) - r;
                if (Math.abs(dx) <= 1 && Math.abs(dz) <= 1) {
                    continue;
                }
                int roll = random.nextInt(100);
                BlockState plant = roll < 45 ? Blocks.LEAF_LITTER.defaultBlockState()
                        : roll < 65 ? Blocks.SHORT_GRASS.defaultBlockState()
                        : roll < 80 ? Blocks.FERN.defaultBlockState()
                        : Blocks.BUSH.defaultBlockState();
                for (int dy = 3; dy >= -4; dy--) {
                    BlockPos p = origin.offset(dx, dy, dz);
                    if (level.isEmptyBlock(p) && isSoil(level.getBlockState(p.below()))) {
                        if (plant.canSurvive(level, p)) {
                            level.setBlock(p, plant, Block.UPDATE_CLIENTS);
                        }
                        break;
                    }
                }
            }
        }
    }

    @Override
    public void onInitialize() {
        Registry.register(BuiltInRegistries.FEATURE, Barkful.id("template_tree"),
                new TemplateTreeFeature(Config.CODEC));
        ForestSpawn.register();
    }
}
