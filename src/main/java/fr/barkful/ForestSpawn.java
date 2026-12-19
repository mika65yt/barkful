package fr.barkful;

import com.mojang.datafixers.util.Pair;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * On a brand new world, moves the world spawn into the nearest oak forest
 * (forest or flower forest), so the player starts among the hand-built oaks.
 * Existing worlds are never touched.
 */
public final class ForestSpawn {
    private static final Logger LOG = LoggerFactory.getLogger("barkful");

    private ForestSpawn() {
    }

    public static void register() {
        ServerLifecycleEvents.SERVER_STARTED.register(ForestSpawn::onStarted);
    }

    private static void onStarted(MinecraftServer server) {
        ServerLevel level = server.overworld();
        if (level == null || level.getGameTime() > 20) {
            return; // not a new world
        }
        Pair<BlockPos, Holder<Biome>> found = level.findClosestBiome3d(
                b -> b.is(Biomes.FOREST) || b.is(Biomes.FLOWER_FOREST),
                new BlockPos(0, 64, 0), 4000, 32, 64);
        if (found == null) {
            LOG.info("[barkful] no oak forest within 4000 blocks, vanilla spawn kept");
            return;
        }
        BlockPos p = found.getFirst();
        int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, p.getX(), p.getZ());
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(),
                "setworldspawn " + p.getX() + " " + y + " " + p.getZ());
        LOG.info("[barkful] spawn moved to oak forest at {} {} {}", p.getX(), y, p.getZ());
    }
}
