#!/usr/bin/env python3
"""Generate what Block Cannon ships once for each kind of plank, and the trims on a barrel.

Vanilla is the source of truth: the planks are its own planks tag, the trim patterns its
own trim recipes, the colours its own trim palettes, and a pattern on a barrel is the chest
of that pattern's worn armor trim (its two sleeves where the chest is bare), whose eight by twelve pixels are what one side of the
barrel has room for. Hand made and left alone: the template models and block/barrel.json.

Each pattern is one sheet of white masks, one for each shade, tinted as it is drawn with
the material's colour for that shade, the way Smithing Templates draws its tools.

Usage: python3 generate_cannons.py [path/to/minecraft.jar]
"""

import json
import os
import shutil
import zipfile

import generate_icon as png

MOD_ID = png.MOD_ID
RESOURCES = os.path.join(png.HERE, "src/main/resources")
ASSETS = os.path.join(RESOURCES, "assets", MOD_ID)
DATA = os.path.join(RESOURCES, "data", MOD_ID)
JAR = zipfile.ZipFile(png.find_jar())

# The front of the chest in a worn armor texture.
CHEST = (20, 20)
# The front of the right sleeve; the left is its mirror.
SLEEVE = (44, 20)
WIDE, LONG = 8, 12
# A sheet is four by four cells: each shade upright in one, and lying on its side in the next.
CELL, CELLS = 16, 4
# How far the inlay stands off the barrel, so the two never flicker into each other.
PROUD = 0.1
WHITE, CLEAR = (255, 255, 255, 255), (0, 0, 0, 0)


def read(path):
    return json.loads(JAR.read(path))


def names(prefix, suffix):
    return sorted(n for n in JAR.namelist() if n.startswith(prefix) and n.endswith(suffix))


def path_of(identifier):
    return identifier.split(":", 1)[-1]


def write(path, value, compact=False):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w") as out:
        out.write(json.dumps(value, separators=(",", ":")) if compact else json.dumps(value, indent="\t"))
        out.write("\n")


def fresh(folder):
    shutil.rmtree(folder, ignore_errors=True)
    os.makedirs(folder)


def model(name):
    return {"type": "minecraft:model", "model": "%s:%s" % (MOD_ID, name)}


# --- One for each kind of plank ---

def woods():
    return [path_of(p)[:-len("_planks")] for p in read("data/minecraft/tags/item/planks.json")["values"]]


def write_wood(wood, overlays):
    cannon = "%s_block_cannon" % wood
    ident = "%s:%s" % (MOD_ID, cannon)
    planks = "minecraft:%s_planks" % wood
    textures = {"wood": "minecraft:block/%s_planks" % wood}
    write(os.path.join(ASSETS, "blockstates", cannon + ".json"), {"variants": {"": {"model": "%s:block/%s_mount" % (MOD_ID, wood)}}})
    write(os.path.join(ASSETS, "models/block", wood + "_mount.json"), {"parent": MOD_ID + ":block/template_mount", "textures": textures})
    write(os.path.join(ASSETS, "models/block", wood + "_yoke.json"), {"parent": MOD_ID + ":block/template_yoke", "textures": textures})
    write(os.path.join(ASSETS, "models/item", cannon + ".json"), {"parent": MOD_ID + ":item/template_block_cannon", "textures": textures})
    write(os.path.join(ASSETS, "items", wood + "_yoke.json"), {"model": model("block/%s_yoke" % wood)})
    write(os.path.join(ASSETS, "items", cannon + ".json"), trimmed(model("item/" + cannon), overlays), compact=True)
    write(os.path.join(DATA, "recipe", cannon + ".json"), {
        "type": "minecraft:crafting_shaped", "category": "redstone", "group": "block_cannon",
        "key": {"I": "minecraft:iron_ingot", "F": "minecraft:flint_and_steel", "P": planks},
        "pattern": ["III", "IFI", "PPP"], "result": {"id": ident}})
    write(os.path.join(DATA, "advancement/recipes/redstone", cannon + ".json"), {
        "parent": "minecraft:recipes/root",
        "criteria": {
            "has_gunpowder": {"trigger": "minecraft:inventory_changed", "conditions": {"items": [{"items": "minecraft:gunpowder"}]}},
            "has_the_recipe": {"trigger": "minecraft:recipe_unlocked", "conditions": {"recipes": ident}}},
        "requirements": [["has_the_recipe", "has_gunpowder"]], "rewards": {"recipes": [ident]}})
    write(os.path.join(DATA, "loot_table/blocks", cannon + ".json"), {
        "type": "minecraft:block",
        "pools": [{"rolls": 1, "condition": {"type": "minecraft:survives_explosion"}, "entries": [{
            "type": "minecraft:item", "name": ident,
            "modifier": {"type": "minecraft:copy_components", "source": "block_entity",
                         "include": ["minecraft:custom_name", "minecraft:trim"]}}]}],
        "random_sequence": "%s:blocks/%s" % (MOD_ID, cannon)})


# --- Trims ---

def trims():
    """Pattern id to its chest, as rows of indexes into trim_base, None where bare."""
    base = png.decode_png(JAR.read("assets/minecraft/textures/palettes/trim_base.png"))[0]
    found = {}
    for name in names("data/minecraft/recipe/", "_smithing_trim.json"):
        pattern = read(name)["pattern"]
        asset = path_of(read("data/minecraft/trim_pattern/%s.json" % path_of(pattern))["asset_id"])
        worn = png.decode_png(JAR.read("assets/minecraft/textures/trims/entity/humanoid/%s.png" % asset))

        def window(corner, wide):
            left, top = corner
            return [[base.index(worn[top + y][left + x]) if worn[top + y][left + x][3] else None for x in range(wide)] for y in range(LONG)]

        art = window(CHEST, WIDE)
        if not any(px is not None for row in art for px in row):
            art = [row + row[::-1] for row in window(SLEEVE, WIDE // 2)]
        if not any(px is not None for row in art for px in row):
            raise SystemExit("%s has nothing on its chest or its sleeves to draw" % pattern)
        found[pattern] = art
    return found


def materials():
    """Material id to its colour for each shade."""
    found = {}
    for name in names("data/minecraft/trim_material/", ".json"):
        palette = path_of(read(name)["palette_id"]).split("/")[-1]
        row = png.decode_png(JAR.read("assets/minecraft/textures/palettes/trim/%s.png" % palette))[0]
        found["minecraft:" + os.path.basename(name)[:-len(".json")]] = [r << 16 | g << 8 | b for r, g, b, _ in row]
    return found


def write_pattern(pattern, chest):
    """The sheet and both overlays of one pattern. Which shades it uses, in the order they are tinted."""
    shades = sorted({px for row in chest for px in row if px is not None})
    if len(shades) * 2 > CELLS * CELLS:
        raise SystemExit("%s uses %d shades, more than a sheet holds" % (pattern, len(shades)))
    size = CELL * CELLS
    sheet = [[CLEAR] * size for _ in range(size)]
    elements = []
    for tint, shade in enumerate(shades):
        ux, uy = tint * 2 % CELLS * CELL, tint * 2 // CELLS * CELL
        lx = ux + CELL
        for y, row in enumerate(chest):
            for x, px in enumerate(row):
                if px == shade:
                    sheet[uy + y][ux + x] = WHITE
                    sheet[uy + x][lx + y] = WHITE
        elements += inlay(tint, ux, uy, lx)
    name = path_of(pattern)
    png.write_png(os.path.join(ASSETS, "textures/block/trim", name + ".png"), sheet)
    texture = "%s:block/trim/%s" % (MOD_ID, name)
    write(os.path.join(ASSETS, "models/block/trim", name + ".json"), {"textures": {"trim": texture, "particle": texture}, "elements": elements}, compact=True)
    up = [dict(e, **{"from": [e["from"][0], e["from"][1] + 5, e["from"][2]], "to": [e["to"][0], e["to"][1] + 5, e["to"][2]]}) for e in elements]
    write(os.path.join(ASSETS, "models/item/trim", name + ".json"), {"parent": MOD_ID + ":item/template_block_cannon", "textures": {"trim": texture}, "elements": up}, compact=True)
    return shades


def inlay(tint, ux, uy, lx):
    """One shade laid round the barrel, its collar toward the muzzle, and on the breech."""
    scale = 16 / (CELL * CELLS)

    def face(u0, v0, u1, v1):
        return {"uv": [round(n * scale, 4) for n in (u0, v0, u1, v1)], "texture": "#trim", "tintindex": tint}

    def round_the(low, high, start, end, first):
        """The chest's rows from first, one a pixel, from the end nearest the muzzle back."""
        last = first + end - start
        # Rows run back along the barrel, so along z they are read from the last to the first.
        flat = face(ux, uy + last, ux + WIDE, uy + first)
        under = face(ux, uy + first, ux + WIDE, uy + last)
        east = face(lx + first, uy, lx + last, uy + WIDE)
        west = face(lx + last, uy, lx + first, uy + WIDE)
        return [{"from": [4, low - PROUD, start], "to": [12, high + PROUD, end], "faces": {"up": flat, "down": under}},
                {"from": [low - PROUD, 4, start], "to": [high + PROUD, 12, end], "faces": {"east": east, "west": west}}]

    return (round_the(3, 13, 16, 22, 0) + round_the(4, 12, 4, 16, 0)
            + [{"from": [4, 4, -2 - PROUD], "to": [12, 12, -2], "faces": {"north": face(ux, uy, ux + WIDE, uy + WIDE)}}])


def by_trim(folder, shades, colours):
    """Pattern and material together, picked by the trim the stack carries."""
    return {"type": "minecraft:select", "property": "minecraft:component", "component": "minecraft:trim",
            "cases": [{"when": {"material": material, "pattern": pattern},
                       "model": dict(model("%s/trim/%s" % (folder, path_of(pattern))),
                                     tints=[{"type": "minecraft:constant", "value": colour[s]} for s in used])}
                      for pattern, used in sorted(shades.items()) for material, colour in sorted(colours.items())],
            "fallback": {"type": "minecraft:empty"}}


def trimmed(plain, overlays):
    return {"model": {"type": "minecraft:composite", "models": [plain, overlays]}}


def main():
    for folder in ("blockstates", "items", "models/block/trim", "models/item/trim", "textures/block/trim"):
        fresh(os.path.join(ASSETS, folder))
    for folder in ("recipe", "advancement/recipes/redstone", "loot_table/blocks"):
        fresh(os.path.join(DATA, folder))
    colours = materials()
    shades = {pattern: write_pattern(pattern, chest) for pattern, chest in trims().items()}
    write(os.path.join(ASSETS, "items/barrel.json"), trimmed(model("block/barrel"), by_trim("block", shades, colours)), compact=True)
    write(os.path.join(ASSETS, "items/landing_mark.json"), {"model": model("item/landing_mark")})
    overlays = by_trim("item", shades, colours)
    kinds = woods()
    for wood in kinds:
        write_wood(wood, overlays)
    cannons = ["%s:%s_block_cannon" % (MOD_ID, wood) for wood in kinds]
    for kind in ("block", "item"):
        write(os.path.join(DATA, "tags", kind, "block_cannons.json"), {"values": cannons})
    tag = "#%s:block_cannons" % MOD_ID
    write(os.path.join(RESOURCES, "data/minecraft/tags/block/mineable/pickaxe.json"), {"values": [tag]})
    # What Smithing Templates' table takes. Without that mod nothing reads it.
    write(os.path.join(RESOURCES, "data/smithing-templates-justfatlard/tags/item/trimmable.json"), {"values": [tag]})
    lang = os.path.join(ASSETS, "lang/en_us.json")
    said = {k: v for k, v in json.load(open(lang)).items() if not k.startswith("block." + MOD_ID)}
    write(lang, {**{"block.%s.%s_block_cannon" % (MOD_ID, w): w.replace("_", " ").title() + " Block Cannon" for w in kinds}, **said})
    print("%d cannons, %d patterns in %d materials" % (len(kinds), len(shades), len(colours)))


if __name__ == "__main__":
    main()
