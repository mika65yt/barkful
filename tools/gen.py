#!/usr/bin/env python3
"""Generates every JSON resource of Barkful (blockstates, models, item models,
loot tables, recipes, tags, translations) and the Java wood list.
Run from the project root:  python3 tools/gen.py
"""
import json, os, shutil

MOD = "barkful"
ROOT = os.path.join(os.path.dirname(__file__), "..", "src", "main", "resources")
ASSETS = os.path.join(ROOT, "assets", MOD)
DATA = os.path.join(ROOT, "data")

# (base block id, texture, english name, french name, Java constant, flammable)
WOODS = []
OVERWORLD = [
    ("oak", "Oak", "chêne"),
    ("spruce", "Spruce", "sapin"),
    ("birch", "Birch", "bouleau"),
    ("jungle", "Jungle", "acajou"),
    ("acacia", "Acacia", "acacia"),
    ("dark_oak", "Dark Oak", "chêne noir"),
    ("mangrove", "Mangrove", "palétuvier"),
    ("cherry", "Cherry", "cerisier"),
    ("pale_oak", "Pale Oak", "chêne pâle"),
]
for wid, en, fr in OVERWORLD:
    WOODS.append((f"{wid}_wood", f"{wid}_log", f"{en} Wood", f"bois de {fr}", True))
    WOODS.append((f"stripped_{wid}_wood", f"stripped_{wid}_log", f"Stripped {en} Wood", f"bois de {fr} écorcé", True))
for wid, en, fr in [("crimson", "Crimson", "carmin"), ("warped", "Warped", "biscornues")]:
    WOODS.append((f"{wid}_hyphae", f"{wid}_stem", f"{en} Hyphae", f"hyphes {fr}", False))
    WOODS.append((f"stripped_{wid}_hyphae", f"stripped_{wid}_stem", f"Stripped {en} Hyphae",
                  f"hyphes {fr} écorcées", False))

SHAPES = ["slab", "stairs", "fence", "layer"]
FR_SHAPE = {"slab": "Dalle", "stairs": "Escalier", "fence": "Barrière", "layer": "Couche"}
EN_SHAPE = {"slab": "Slab", "stairs": "Stairs", "fence": "Fence", "layer": "Layer"}


def write(path, obj):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w", encoding="utf-8") as f:
        json.dump(obj, f, indent=2, ensure_ascii=False)
        f.write("\n")


def bs(name, obj):
    write(os.path.join(ASSETS, "blockstates", name + ".json"), obj)


def model(name, obj):
    write(os.path.join(ASSETS, "models", "block", name + ".json"), obj)


def item_model(name, model_ref):
    write(os.path.join(ASSETS, "items", name + ".json"),
          {"model": {"type": "minecraft:model", "model": model_ref}})


def loot(name, obj):
    write(os.path.join(DATA, MOD, "loot_table", "blocks", name + ".json"), obj)


def recipe(name, obj):
    write(os.path.join(DATA, MOD, "recipe", name + ".json"), obj)


def m(name):
    return f"{MOD}:block/{name}"


def simple_loot(name, functions=None):
    entry = {"type": "minecraft:item", "name": f"{MOD}:{name}"}
    if functions:
        entry["functions"] = functions
    return {
        "type": "minecraft:block",
        "pools": [{
            "rolls": 1, "bonus_rolls": 0,
            "entries": [entry],
            "conditions": [{"condition": "minecraft:survives_explosion"}],
        }],
        "random_sequence": f"{MOD}:blocks/{name}",
    }


def stairs_blockstate(name):
    base, inner, outer = m(name), m(name + "_inner"), m(name + "_outer")
    # y rotation per (half, facing, shape) copied from vanilla oak_stairs
    rot = {
        "bottom": {
            "east":  {"straight": 0,   "outer_right": 0,   "outer_left": 270, "inner_right": 0,   "inner_left": 270},
            "west":  {"straight": 180, "outer_right": 180, "outer_left": 90,  "inner_right": 180, "inner_left": 90},
            "south": {"straight": 90,  "outer_right": 90,  "outer_left": 0,   "inner_right": 90,  "inner_left": 0},
            "north": {"straight": 270, "outer_right": 270, "outer_left": 180, "inner_right": 270, "inner_left": 180},
        },
        "top": {
            "east":  {"straight": 0,   "outer_right": 90,  "outer_left": 0,   "inner_right": 90,  "inner_left": 0},
            "west":  {"straight": 180, "outer_right": 270, "outer_left": 180, "inner_right": 270, "inner_left": 180},
            "south": {"straight": 90,  "outer_right": 180, "outer_left": 90,  "inner_right": 180, "inner_left": 90},
            "north": {"straight": 270, "outer_right": 0,   "outer_left": 270, "inner_right": 0,   "inner_left": 270},
        },
    }
    variants = {}
    for half, facings in rot.items():
        for facing, shapes in facings.items():
            for shape, y in shapes.items():
                mdl = base if shape == "straight" else (inner if shape.startswith("inner") else outer)
                v = {"model": mdl}
                if half == "top":
                    v["x"] = 180
                if y:
                    v["y"] = y
                if half == "top" or y:
                    v["uvlock"] = True
                variants[f"facing={facing},half={half},shape={shape}"] = v
    return {"variants": variants}


def write_icon():
    """Draws the 16x16 pixel-art icon (stairs made of bark) as a 256x256 PNG."""
    import random, struct, zlib
    rnd = random.Random(4)
    S, SCALE = 16, 16
    bark = [(77, 58, 36), (92, 70, 43), (104, 81, 50), (64, 48, 30), (115, 90, 56)]

    def inside(x, y):
        return y >= 11 or (y >= 6 and x < 11) or (y >= 1 and x < 5)

    px = [[(0, 0, 0, 0)] * S for _ in range(S)]
    for x in range(S):
        col = rnd.choice(bark)
        for y in range(S):
            if inside(x, y):
                c = col if rnd.random() < 0.7 else rnd.choice(bark)
                if (x + y * 3) % 7 == 0:
                    c = (52, 39, 24)
                px[y][x] = c + (255,)
    for x in range(S):
        for y in range(S):
            if inside(x, y) and (y == 0 or not inside(x, y - 1)):
                r, g, b, _a = px[y][x]
                px[y][x] = (min(255, r + 35), min(255, g + 30), min(255, b + 20), 255)
    raw = b""
    for y in range(S * SCALE):
        row = b"".join(bytes(px[y // SCALE][x // SCALE]) for x in range(S * SCALE))
        raw += b"\x00" + row

    def chunk(tag, data):
        return struct.pack(">I", len(data)) + tag + data + struct.pack(">I", zlib.crc32(tag + data) & 0xffffffff)

    png = b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", S * SCALE, S * SCALE, 8, 6, 0, 0, 0))
    png += chunk(b"IDAT", zlib.compress(raw, 9)) + chunk(b"IEND", b"")
    os.makedirs(ASSETS, exist_ok=True)
    with open(os.path.join(ASSETS, "icon.png"), "wb") as f:
        f.write(png)


def main():
    for d in (ASSETS, os.path.join(DATA, MOD)):
        if os.path.isdir(d):
            shutil.rmtree(d)

    write_icon()

    tags = {k: [] for k in ["mineable/axe", "wooden_slabs", "wooden_stairs", "wooden_fences",
                             "slabs", "stairs", "fences"]}
    lang_en, lang_fr = {f"itemGroup.{MOD}": "Barkful"}, {f"itemGroup.{MOD}": "Barkful"}

    for base, tex, en, fr, _flam in WOODS:
        t = f"minecraft:block/{tex}"
        full = f"minecraft:block/{base}"
        three = {"bottom": t, "top": t, "side": t}

        # ---- slab
        n = f"{base}_slab"
        model(n, {"parent": "minecraft:block/slab", "textures": three})
        model(n + "_top", {"parent": "minecraft:block/slab_top", "textures": three})
        bs(n, {"variants": {"type=bottom": {"model": m(n)}, "type=top": {"model": m(n + "_top")},
                            "type=double": {"model": full}}})
        item_model(n, m(n))
        loot(n, simple_loot(n, [{
            "function": "minecraft:set_count", "count": 2, "add": False,
            "conditions": [{"condition": "minecraft:block_state_property", "block": f"{MOD}:{n}",
                            "properties": {"type": "double"}}]},
            {"function": "minecraft:explosion_decay"}]))
        recipe(n, {"type": "minecraft:crafting_shaped", "category": "building", "group": "barkful_slab",
                   "pattern": ["###"], "key": {"#": f"minecraft:{base}"},
                   "result": {"id": f"{MOD}:{n}", "count": 6}})
        recipe(n + "_from_cutting", {"type": "minecraft:stonecutting", "ingredient": f"minecraft:{base}",
                                     "result": {"id": f"{MOD}:{n}", "count": 2}})
        tags["mineable/axe"].append(n); tags["wooden_slabs"].append(n)

        # ---- stairs
        n = f"{base}_stairs"
        model(n, {"parent": "minecraft:block/stairs", "textures": three})
        model(n + "_inner", {"parent": "minecraft:block/inner_stairs", "textures": three})
        model(n + "_outer", {"parent": "minecraft:block/outer_stairs", "textures": three})
        bs(n, stairs_blockstate(n))
        item_model(n, m(n))
        loot(n, simple_loot(n))
        recipe(n, {"type": "minecraft:crafting_shaped", "category": "building", "group": "barkful_stairs",
                   "pattern": ["#  ", "## ", "###"], "key": {"#": f"minecraft:{base}"},
                   "result": {"id": f"{MOD}:{n}", "count": 4}})
        recipe(n + "_from_cutting", {"type": "minecraft:stonecutting", "ingredient": f"minecraft:{base}",
                                     "result": {"id": f"{MOD}:{n}", "count": 1}})
        tags["mineable/axe"].append(n); tags["wooden_stairs"].append(n)

        # ---- fence
        n = f"{base}_fence"
        model(n + "_post", {"parent": "minecraft:block/fence_post", "textures": {"texture": t}})
        model(n + "_side", {"parent": "minecraft:block/fence_side", "textures": {"texture": t}})
        model(n + "_inventory", {"parent": "minecraft:block/fence_inventory", "textures": {"texture": t}})
        parts = [{"apply": {"model": m(n + "_post")}}]
        for side, y in (("north", 0), ("east", 90), ("south", 180), ("west", 270)):
            a = {"model": m(n + "_side"), "uvlock": True}
            if y:
                a["y"] = y
            parts.append({"when": {side: "true"}, "apply": a})
        bs(n, {"multipart": parts})
        item_model(n, m(n + "_inventory"))
        loot(n, simple_loot(n))
        recipe(n, {"type": "minecraft:crafting_shaped", "category": "misc", "group": "barkful_fence",
                   "pattern": ["W#W", "W#W"], "key": {"W": f"minecraft:{base}", "#": "minecraft:stick"},
                   "result": {"id": f"{MOD}:{n}", "count": 3}})
        tags["mineable/axe"].append(n); tags["wooden_fences"].append(n)

        # ---- layer (like snow layers, 1 to 8)
        n = f"{base}_layer"
        variants = {}
        for i in range(1, 8):
            model(f"{n}_height{2 * i}", {"parent": f"minecraft:block/snow_height{2 * i}",
                                         "textures": {"texture": t, "particle": t}})
            variants[f"layers={i}"] = {"model": m(f"{n}_height{2 * i}")}
        variants["layers=8"] = {"model": full}
        bs(n, {"variants": variants})
        item_model(n, m(f"{n}_height2"))
        loot(n, simple_loot(n, [
            {"function": "minecraft:set_count", "count": i, "add": False,
             "conditions": [{"condition": "minecraft:block_state_property", "block": f"{MOD}:{n}",
                             "properties": {"layers": str(i)}}]} for i in range(2, 9)
        ] + [{"function": "minecraft:explosion_decay"}]))
        recipe(n + "_from_cutting", {"type": "minecraft:stonecutting", "ingredient": f"minecraft:{base}",
                                     "result": {"id": f"{MOD}:{n}", "count": 8}})
        recipe(n + "_to_block", {"type": "minecraft:crafting_shapeless", "category": "building",
                                 "group": "barkful_layer_to_block",
                                 "ingredients": [f"{MOD}:{n}"] * 8,
                                 "result": {"id": f"minecraft:{base}", "count": 1}})
        tags["mineable/axe"].append(n)

        for s in SHAPES:
            key = f"block.{MOD}.{base}_{s}"
            lang_en[key] = f"{en} {EN_SHAPE[s]}"
            elide = fr[0] in "aeiouhé"
            lang_fr[key] = f"{FR_SHAPE[s]} {'d' + chr(39) if elide else 'de '}{fr}"

    # ---- tags (block + item where relevant)
    def tag(kind, name, values):
        write(os.path.join(DATA, "minecraft", "tags", kind, name + ".json"),
              {"replace": False, "values": [f"{MOD}:{v}" for v in values]})

    tag("block", "mineable/axe", tags["mineable/axe"])
    for t_ in ("wooden_slabs", "wooden_stairs", "wooden_fences"):
        tag("block", t_, tags[t_])
        tag("item", t_, tags[t_])

    write(os.path.join(ASSETS, "lang", "en_us.json"), lang_en)
    write(os.path.join(ASSETS, "lang", "fr_fr.json"), lang_fr)

    # ---- Java list of woods
    java = os.path.join(os.path.dirname(__file__), "..", "src", "main", "java", "fr", "barkful", "Woods.java")
    lines = ["package fr.barkful;", "", "import net.minecraft.world.level.block.Block;",
             "import net.minecraft.world.level.block.Blocks;", "",
             "/** Generated by tools/gen.py - do not edit by hand. */",
             "public final class Woods {", "    private Woods() {}", "",
             "    public record Wood(String name, Block base, boolean flammable) {}", "",
             "    public static final Wood[] ALL = {"]
    for base, _t, _en, _fr, flam in WOODS:
        lines.append(f'        new Wood("{base}", Blocks.{base.upper()}, {str(flam).lower()}),')
    lines += ["    };", "}", ""]
    with open(java, "w", encoding="utf-8") as f:
        f.write("\n".join(lines))

    print(f"{len(WOODS)} woods x {len(SHAPES)} shapes = {len(WOODS) * len(SHAPES)} blocks")


if __name__ == "__main__":
    main()
