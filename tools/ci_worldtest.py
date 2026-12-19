#!/usr/bin/env python3
"""CI only: prepares run/ so the dev server generates a flat FOREST world with real biome
decoration (trees), then a test datapack checks that the hand-built oaks really generate.
Results are printed in the server log as lines starting with BARKFUL_TEST."""
import json, os

RUN = "run"
os.makedirs(RUN, exist_ok=True)
open(os.path.join(RUN, "eula.txt"), "w").write("eula=true\n")

settings = {
    "biome": "minecraft:forest",
    "layers": [
        {"block": "minecraft:bedrock", "height": 1},
        {"block": "minecraft:dirt", "height": 2},
        {"block": "minecraft:grass_block", "height": 1},
    ],
    "features": True,
    "lakes": False,
}
open(os.path.join(RUN, "server.properties"), "w").write(
    "online-mode=false\n"
    "level-type=minecraft\\:flat\n"
    "generator-settings=" + json.dumps(settings, separators=(",", ":")) + "\n"
)

dp = os.path.join(RUN, "world", "datapacks", "barkful_test")
def w(rel, text):
    p = os.path.join(dp, rel)
    os.makedirs(os.path.dirname(p), exist_ok=True)
    open(p, "w", newline="\n").write(text)

w("pack.mcmeta", json.dumps({"pack": {"description": "Barkful CI test", "min_format": 94, "max_format": 140}}))
w("data/minecraft/tags/function/load.json", json.dumps({"values": ["barkful_test:start"]}))
w("data/barkful_test/function/start.mcfunction", "\n".join([
    "scoreboard objectives add bt dummy",
    "forceload add -64 -64 63 63",
    "forceload add 192 0 207 63",
    "schedule function barkful_test:check 300t",
    "say BARKFUL_TEST started",
]) + "\n")
# grass is at y=-61 in this flat world, trees start at y=-60
w("data/barkful_test/function/check.mcfunction", "\n".join([
    # 1. direct placement on a hand-made platform
    "fill 192 50 0 207 50 15 minecraft:grass_block",
    "execute store success score #place bt run place feature barkful_trees:chenes 200 51 8",
    "execute if score #place bt matches 1 run say BARKFUL_TEST place_ok",
    "execute unless score #place bt matches 1 run say BARKFUL_TEST place_FAILED",
    "fill 192 50 20 207 50 35 minecraft:grass_block",
    "execute store success score #bpl bt run place feature barkful_trees:bouleaux 204 51 28",
    "execute if score #bpl bt matches 1 run say BARKFUL_TEST birch_place_ok",
    "execute unless score #bpl bt matches 1 run say BARKFUL_TEST birch_place_FAILED",
    # village tree: must grow on open ground and refuse to cut into a wall
    "fill 192 50 40 207 50 63 minecraft:grass_block",
    "execute store success score #vil bt run place feature barkful_trees:chenes_village 199 51 44",
    "execute if score #vil bt matches 1 run say BARKFUL_TEST village_place_ok",
    "execute unless score #vil bt matches 1 run say BARKFUL_TEST village_place_FAILED",
    "fill 199 53 56 203 58 56 minecraft:cobblestone",
    "execute store success score #blk bt run place feature barkful_trees:chenes_village 200 51 57",
    "execute if score #blk bt matches 1 run say BARKFUL_TEST village_wall_CUT",
    "execute unless score #blk bt matches 1 run say BARKFUL_TEST village_wall_respected",
    "execute store success score #tpl bt run place template barkful_trees:chene_1 196 51 24",
    "execute if score #tpl bt matches 1 run say BARKFUL_TEST template_ok",
    "execute unless score #tpl bt matches 1 run say BARKFUL_TEST template_FAILED",
    # 2. real world generation in the forest: count trunk bases of the hand-built oaks
    #    (oak_wood) and hand-built birches (birch_wood)
    "execute store result score #oaks bt run fill -64 -60 -64 63 -60 63 minecraft:air replace minecraft:oak_wood",
    "execute store result score #birch bt run fill -64 -60 -64 63 -60 63 minecraft:air replace minecraft:birch_wood",
    "execute if score #oaks bt matches 1.. run say BARKFUL_TEST forest_oaks_ok",
    "execute unless score #oaks bt matches 1.. run say BARKFUL_TEST forest_oaks_NONE",
    "execute if score #birch bt matches 1.. run say BARKFUL_TEST forest_birches_ok",
    "execute unless score #birch bt matches 1.. run say BARKFUL_TEST forest_birches_NONE",
    # block layers: floor and ceiling variants exist
    "setblock 205 60 12 barkful:stone_layer[half=top,layers=3]",
    "execute if block 205 60 12 barkful:stone_layer[half=top,layers=3] run say BARKFUL_TEST layer_top_ok",
    "setblock 205 52 12 barkful:oak_wood_layer[half=bottom,layers=5]",
    "execute if block 205 52 12 barkful:oak_wood_layer[half=bottom,layers=5] run say BARKFUL_TEST wood_layer_ok",
    "say BARKFUL_TEST done",
]) + "\n")
print("CI world test prepared")
