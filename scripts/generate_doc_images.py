#!/usr/bin/env python3
"""Regenerates the images used by the Markdown files in docs/ (written to docs/images/).

Mod textures come straight from src/main/resources, recipes are read from the recipe JSON files, and vanilla
textures are read from the Minecraft 1.21.1 client jar in the Gradle cache (override with MC_CLIENT_JAR).
Requires Pillow:  pip install pillow
"""
import json
import os
import sys
import zipfile
from pathlib import Path

from PIL import Image, ImageDraw, ImageFont

ROOT = Path(__file__).resolve().parent.parent
TEX = ROOT / "src/main/resources/assets/logicraft/textures"
RECIPES = ROOT / "src/main/resources/data/logicraft/recipe"
OUT = ROOT / "docs/images"
CLIENT_JAR = Path(os.environ.get(
    "MC_CLIENT_JAR", Path.home() / ".gradle/caches/neoformruntime/artifacts/minecraft_1.21.1_client.jar"))

ICON = 32      # logical size of one icon
SLOT = 36      # logical size of one inventory slot
FONTS = ["/System/Library/Fonts/Menlo.ttc", "/System/Library/Fonts/Supplemental/Arial Bold.ttf",
         "/usr/share/fonts/truetype/dejavu/DejaVuSansMono-Bold.ttf"]

jar = zipfile.ZipFile(CLIENT_JAR)


def font(size):
    for path in FONTS:
        if os.path.exists(path):
            return ImageFont.truetype(path, size)
    return ImageFont.load_default(size)


# ---------------------------------------------------------------- textures

def mc_tex(path):
    with jar.open(f"assets/minecraft/textures/{path}.png") as f:
        return Image.open(f).convert("RGBA")


def mod_tex(path):
    img = Image.open(TEX / f"{path}.png").convert("RGBA")
    return img.crop((0, 0, img.width, img.width)) if img.height > img.width else img  # first animation frame


def faces16(img):
    return img.resize((16, 16), Image.NEAREST)


def affine_face(canvas, face, origin, u, v, shade):
    """Draws a 16x16 texture onto a parallelogram: origin + u*s/16 + v*t/16."""
    (ux, uy), (vx, vy) = ((u[0] / 16, u[1] / 16), (v[0] / 16, v[1] / 16))
    det = ux * vy - vx * uy
    ia, ib, ic, id_ = vy / det, -vx / det, -uy / det, ux / det
    coeffs = (ia, ib, -(ia * origin[0] + ib * origin[1]), ic, id_, -(ic * origin[0] + id_ * origin[1]))
    out = face.transform(canvas.size, Image.AFFINE, coeffs, resample=Image.NEAREST)
    if shade < 1:
        r, g, b, a = out.split()
        r, g, b = (c.point(lambda x: int(x * shade)) for c in (r, g, b))
        out = Image.merge("RGBA", (r, g, b, a))
    canvas.alpha_composite(out)


def cube(top, left, right):
    canvas = Image.new("RGBA", (ICON, ICON))
    affine_face(canvas, faces16(top), (16, 0), (16, 8), (-16, 8), 1.0)
    affine_face(canvas, faces16(left), (0, 8), (16, 8), (0, 16), 0.8)
    affine_face(canvas, faces16(right), (16, 16), (16, -8), (0, 16), 0.6)
    return canvas


def chest():
    sheet = mc_tex("entity/chest/normal")

    def column(lid_box, body_box):
        lid, body = sheet.crop(lid_box), sheet.crop(body_box)
        col = Image.new("RGBA", (lid.width, lid.height + body.height))
        col.paste(lid, (0, 0))
        col.paste(body, (0, lid.height))
        return col

    front = column((14, 14, 28, 19), (14, 33, 28, 43))
    front.alpha_composite(sheet.crop((1, 1, 3, 5)), (6, 3))
    side = column((0, 14, 14, 19), (0, 33, 14, 43))
    return cube(sheet.crop((14, 0, 28, 14)), front, side)


def flat(img):
    return img.resize((ICON, ICON), Image.NEAREST)


VANILLA_BLOCKS = {
    "crafting_table": lambda: cube(mc_tex("block/crafting_table_top"), mc_tex("block/crafting_table_front"), mc_tex("block/crafting_table_side")),
    "dispenser": lambda: cube(mc_tex("block/furnace_top"), mc_tex("block/dispenser_front"), mc_tex("block/furnace_side")),
    "dropper": lambda: cube(mc_tex("block/furnace_top"), mc_tex("block/dropper_front"), mc_tex("block/furnace_side")),
    "piston": lambda: cube(mc_tex("block/piston_top"), mc_tex("block/piston_side"), mc_tex("block/piston_side")),
    "stripped_oak_wood": lambda: cube(mc_tex("block/stripped_oak_log"), mc_tex("block/stripped_oak_log"), mc_tex("block/stripped_oak_log")),
    "glass": lambda: cube(*[mc_tex("block/glass")] * 3),
    "glass_pane": lambda: flat(mc_tex("block/glass")),
    "stone": lambda: cube(*[mc_tex("block/stone")] * 3),
    "redstone_block": lambda: cube(*[mc_tex("block/redstone_block")] * 3),
    "emerald_block": lambda: cube(*[mc_tex("block/emerald_block")] * 3),
    "diamond_block": lambda: cube(*[mc_tex("block/diamond_block")] * 3),
    "chest": chest,
    # The Autocrafter has no flat icon: a crafting-table top inside glass walls stands in for it.
    "autocrafter": lambda: cube(mc_tex("block/crafting_table_top"), mc_tex("block/glass"), mc_tex("block/glass")),
    "compass": lambda: flat(mc_tex("item/compass_16")),
}

# Mod blocks have no flat inventory icon, so their top face stands in for them.
MOD_BLOCK_FACES = {
    "storage_vault": "block/storage_vault_top_0", "remote_vault": "block/remote_vault_core",
    "power_controller": "block/power_controller_top", "power_converter": "block/power_converter_top",
    "logi_dynamo": "block/logi_dynamo_top_on", "improved_crafting_grid": "block/improved_crafting_grid_top",
    "redstone_link": "block/redstone_link_in", "pipe_fabricator": "block/pipe_fabricator_top",
    "module_fabricator": "block/module_fabricator_top", "chunk_rod": "item/chunk_rod",
    "connection_pipe": "item/pipe_icon_connection_pipe",
}


def icon(item_id):
    namespace, _, name = item_id.partition(":")
    if namespace == "minecraft":
        if name in VANILLA_BLOCKS:
            return VANILLA_BLOCKS[name]()
        return flat(mc_tex(f"item/{name}"))
    if name == "autocrafter":
        return VANILLA_BLOCKS[name]()
    if name in MOD_BLOCK_FACES:
        return flat(mod_tex(MOD_BLOCK_FACES[name]))
    order = (f"item/pipe_icon_{name}", f"item/{name}") if name.startswith("modular_pipe") else (f"item/{name}", f"item/pipe_icon_{name}")
    for candidate in (*order, f"item/{name.replace('paired_signal_key', 'signal_key_paired')}"):
        if (TEX / f"{candidate}.png").exists():
            return flat(mod_tex(candidate))
    raise SystemExit(f"no texture for {item_id}")


# ---------------------------------------------------------------- drawing

class Canvas:
    """Draws at logical resolution, scales up with nearest-neighbour, then lays smooth text on top."""

    def __init__(self, width, height, scale=2, bg=None):
        self.scale = scale
        self.img = Image.new("RGBA", (width, height), bg or (0, 0, 0, 0))
        self.texts = []

    def rect(self, box, fill, outline=None):
        ImageDraw.Draw(self.img).rectangle(box, fill=fill, outline=outline)

    def slot(self, x, y, item=None, count=1):
        d = ImageDraw.Draw(self.img)
        d.rectangle((x, y, x + SLOT - 1, y + SLOT - 1), fill=(139, 139, 139), outline=None)
        d.line((x, y, x + SLOT - 1, y), fill=(55, 55, 55))
        d.line((x, y, x, y + SLOT - 1), fill=(55, 55, 55))
        d.line((x + 1, y + SLOT - 1, x + SLOT - 1, y + SLOT - 1), fill=(255, 255, 255))
        d.line((x + SLOT - 1, y + 1, x + SLOT - 1, y + SLOT - 1), fill=(255, 255, 255))
        if item:
            self.icon(item, x + (SLOT - ICON) // 2, y + (SLOT - ICON) // 2, count)

    def icon(self, item, x, y, count=1):
        img = item if isinstance(item, Image.Image) else icon(item)
        self.img.alpha_composite(img, (x, y))
        if count > 1:
            self.text(x + ICON + 1, y + ICON - 1, str(count), 17, (255, 255, 255), anchor="rb", shadow=True)

    def arrow(self, x, y, color=(120, 120, 120), length=26):
        d = ImageDraw.Draw(self.img)
        d.rectangle((x, y + 5, x + length - 9, y + 10), fill=color)
        d.polygon([(x + length - 10, y), (x + length, y + 7), (x + length - 10, y + 15)], fill=color)

    def plus(self, x, y, color=(90, 90, 90)):
        d = ImageDraw.Draw(self.img)
        d.rectangle((x + 5, y, x + 7, y + 12), fill=color)
        d.rectangle((x, y + 5, x + 12, y + 7), fill=color)

    def text(self, x, y, string, size, color=(40, 40, 40), anchor="la", shadow=False):
        self.texts.append((x, y, string, size, color, anchor, shadow))

    def save(self, name):
        OUT.mkdir(parents=True, exist_ok=True)
        s = self.scale
        out = self.img.resize((self.img.width * s, self.img.height * s), Image.NEAREST)
        d = ImageDraw.Draw(out)
        for x, y, string, size, color, anchor, shadow in self.texts:
            f = font(size * s // 2 if size > 0 else 12)
            if shadow:
                d.text((x * s + s, y * s + s), string, font=f, fill=(40, 40, 40), anchor=anchor)
            d.text((x * s, y * s), string, font=f, fill=color, anchor=anchor)
        out.save(OUT / f"{name}.png")
        print("wrote", name)


PANEL = (198, 198, 198)


def panel(canvas, box):
    x0, y0, x1, y1 = box
    d = ImageDraw.Draw(canvas.img)
    d.rectangle(box, fill=PANEL)
    d.line((x0, y0, x1, y0), fill=(255, 255, 255))
    d.line((x0, y0, x0, y1), fill=(255, 255, 255))
    d.line((x0, y1, x1, y1), fill=(85, 85, 85))
    d.line((x1, y0, x1, y1), fill=(85, 85, 85))


# ---------------------------------------------------------------- recipes

def item_id(entry):
    return entry["item"] if isinstance(entry, dict) and "item" in entry else None


def pretty(item):
    return item.split(":")[1].replace("_", " ").title()


def crafting_image(name, caption=None):
    data = json.loads((RECIPES / f"{name}.json").read_text())
    cells = [None] * 9
    if data["type"].endswith("shaped"):
        rows = data["pattern"]
        for r, row in enumerate(rows):
            for c, ch in enumerate(row):
                if ch != " ":
                    cells[r * 3 + c] = item_id(data["key"][ch])
    else:
        for i, ing in enumerate(data["ingredients"]):
            cells[i] = ing if isinstance(ing, str) else item_id(ing)
    result = data["result"]
    w, h = 8 + 3 * SLOT + 18 + 26 + 18 + SLOT + 8, 8 + 3 * SLOT + 8
    cv = Canvas(w, h)
    panel(cv, (0, 0, w - 1, h - 1))
    for i, item in enumerate(cells):
        cv.slot(8 + (i % 3) * SLOT, 8 + (i // 3) * SLOT, item)
    cv.arrow(8 + 3 * SLOT + 18, h // 2 - 8)
    cv.slot(w - 8 - SLOT, h // 2 - SLOT // 2, result["id"], result.get("count", 1))
    cv.save(f"recipe_{name}")


def fabricator_image(name):
    data = json.loads((RECIPES / f"{name}.json").read_text())
    ings = data["ingredients"]
    result = data["result"]
    n = len(ings)
    w = 8 + n * SLOT + (n - 1) * 14 + 16 + 44 + 16 + SLOT + 8
    h = 8 + SLOT + 8 + 18
    cv = Canvas(w, h)
    panel(cv, (0, 0, w - 1, h - 1))
    x = 8
    for i, ing in enumerate(ings):
        if i:
            cv.plus(x - 13, 8 + SLOT // 2 - 6)
        cv.slot(x, 8, ing["ingredient"]["item"], ing.get("count", 1))
        x += SLOT + 14
    x += 2
    cv.arrow(x, 8 + SLOT // 2 - 8, length=44)
    cv.text(x + 22, 8 + SLOT + 4, f"{data['rf_cost']} RF", 17, (150, 60, 0), anchor="ma")
    cv.slot(x + 44 + 16, 8, result["id"], result.get("count", 1))
    cv.save(f"recipe_{name}")


def paired_key_image():
    cv = Canvas(8 + 3 * SLOT + 18 + 26 + 18 + SLOT + 8, 8 + SLOT + 8)
    panel(cv, (0, 0, cv.img.width - 1, cv.img.height - 1))
    for i, item in enumerate(["logicraft:signal_key", "minecraft:ender_pearl", "logicraft:signal_key"]):
        cv.slot(8 + i * SLOT, 8, item)
    cv.arrow(8 + 3 * SLOT + 18, 8 + SLOT // 2 - 8)
    cv.slot(cv.img.width - 8 - SLOT, 8, "logicraft:paired_signal_key", 2)
    cv.save("recipe_paired_signal_key")


# ---------------------------------------------------------------- strips and flows

INK = (225, 230, 240)


def strip(name, entries, cols=None, bg=(27, 34, 51), cell_w=96):
    """A row (or grid) of icons with a caption and optional second line under each."""
    cols = cols or len(entries)
    rows = -(-len(entries) // cols)
    w, h = cols * cell_w + 16, rows * 78 + 12
    cv = Canvas(w, h, bg=bg + (255,))
    cv.rect((0, 0, w - 1, h - 1), None, outline=(74, 88, 120))
    for i, (item, title, sub) in enumerate(entries):
        cx, top = 8 + (i % cols) * cell_w + cell_w // 2, 8 + (i // cols) * 78
        cv.icon(item, cx - ICON // 2, top)
        cv.text(cx, top + ICON + 4, title, 15, INK, anchor="ma")
        if sub:
            cv.text(cx, top + ICON + 18, sub, 13, (150, 165, 190), anchor="ma")
    cv.save(name)


def flow(name, nodes, arrows=None, bg=(27, 34, 51), gap=62):
    """nodes: (item, title, sub) laid out left to right with arrows between them (arrows: list of labels)."""
    h = 92
    w = 16 + len(nodes) * 84 + (len(nodes) - 1) * gap
    cv = Canvas(w, h, bg=bg + (255,))
    cv.rect((0, 0, w - 1, h - 1), None, outline=(74, 88, 120))
    for i, (item, title, sub) in enumerate(nodes):
        x = 8 + i * (84 + gap)
        cv.icon(item, x + 26, 8)
        cv.text(x + 42, 46, title, 14, INK, anchor="ma")
        if sub:
            cv.text(x + 42, 62, sub, 12, (150, 165, 190), anchor="ma")
        if i < len(nodes) - 1:
            ax = x + 84 + (gap - 26) // 2
            cv.arrow(ax, 16, color=(110, 150, 200))
            if arrows and arrows[i]:
                cv.text(ax + 13, 36, arrows[i], 12, (150, 165, 190), anchor="ma")
    cv.save(name)


def banner(name, title, subtitle, left, right, accent=(250, 200, 60)):
    cv = Canvas(368, 80, scale=4, bg=(22, 28, 44, 255))
    cv.rect((0, 0, 367, 79), None, outline=(74, 88, 120))
    cv.rect((2, 2, 365, 77), None, outline=(40, 50, 74))
    for i, item in enumerate(left):
        cv.icon(item, 10 + i * 36, 24)
    for i, item in enumerate(reversed(right)):
        cv.icon(item, 368 - 42 - i * 36, 24)
    cv.text(184, 12, title, 40, (240, 240, 232), anchor="ma")
    cv.text(184, 56, subtitle, 20, accent, anchor="ma")
    cv.save(name)


def main():
    # banners
    banner("banner_beginners", "BEGINNER TOOLS", "Mobile Chest  -  Mobile Crafting Grid",
           ["logicraft:mobile_chest"], ["logicraft:mobile_crafting_grid"])
    banner("banner_pipes", "PIPES & MODULES", "Move, route and craft items",
           ["logicraft:iron_supply_pipe", "logicraft:routing_pipe"], ["logicraft:modular_pipe_mk4", "logicraft:emerald_provider_pipe"], (45, 215, 105))
    banner("banner_storage", "STORAGE VAULT", "Cards decide how much it holds",
           ["logicraft:storage_vault"], ["logicraft:storage_card_mk5"], (80, 230, 235))
    banner("banner_remote", "REMOTE STORAGE", "Open a vault from anywhere",
           ["logicraft:remote_vault"], ["logicraft:logistics_tablet"], (45, 215, 105))
    banner("banner_power", "POWER", "RF for the network and your machines",
           ["logicraft:power_controller"], ["logicraft:power_converter"], (250, 200, 60))
    banner("banner_crafting", "AUTOCRAFTING", "Improved Grid  -  Autocrafter  -  Crafting Pipes",
           ["logicraft:improved_crafting_grid"], ["logicraft:autocrafter"], (150, 110, 255))
    banner("banner_redstone", "REDSTONE", "Signals over pipes and across the world",
           ["logicraft:redstone_link"], ["logicraft:redstone_pipe"], (229, 57, 53))

    # recipes
    for r in ["mobile_chest", "storage_vault", "storage_card_mk1", "storage_card_mk2", "storage_card_mk3", "storage_card_mk4",
              "storage_card_mk5", "remote_vault", "remote_key_card", "power_controller", "power_converter",
              "power_upgrade", "redstone_link", "signal_key", "pipe_fabricator", "improved_crafting_grid",
              "welcome_booklet", "recipe_memory_mk1", "recipe_memory_mk2", "recipe_memory_mk3", "recipe_memory_mk4", "mask_card", "chunk_rod", "pipe_plug"]:
        crafting_image(r)
    paired_key_image()
    for r in ["connection_pipe", "routing_pipe", "basic_pipe", "terminus_pipe", "iron_supply_pipe", "iron_provider_pipe",
              "iron_request_pipe", "iron_extractor_pipe", "iron_crafting_pipe", "modular_pipe_mk1", "modular_pipe_mk2",
              "modular_pipe_mk3", "modular_pipe_mk4", "module_fabricator", "autocrafter", "supply_module", "provider_module", "basic_module",
              "iron_extractor_module", "polymorph_module", "supply_mod_module", "crafting_module", "extension_module", "power_module",
              "redstone_module", "redstone_logic_card", "redstone_upgrade", "energy_charger_module", "energy_discharger_module", "energy_supply_module", "redstone_pipe", "gold_power_upgrade", "logistics_tablet"]:
        fabricator_image(r)

    # beginners
    cv = Canvas(8 + SLOT + 14 + 13 + 14 + SLOT + 14 + 26 + 14 + SLOT + 8, 8 + SLOT + 8 + 16)
    panel(cv, (0, 0, cv.img.width - 1, cv.img.height - 1))
    x = 8
    cv.slot(x, 8, "logicraft:mobile_chest")
    x += SLOT + 14
    cv.plus(x, 8 + SLOT // 2 - 6)
    x += 13 + 14
    cv.slot(x, 8, "minecraft:crafting_table")
    x += SLOT + 14
    cv.arrow(x, 8 + SLOT // 2 - 8)
    x += 26 + 14
    cv.slot(x, 8, "logicraft:mobile_crafting_grid")
    cv.text(cv.img.width // 2, 8 + SLOT + 3, "sneak + right-click the table", 13, (60, 60, 60), anchor="ma")
    cv.save("convert_mobile_crafting_grid")

    # pipes
    strip("pipe_tiers", [
        ("logicraft:iron_extractor_pipe", "Iron", "1 item/s"),
        ("logicraft:gold_extractor_pipe", "Gold", "16 items/s"),
        ("logicraft:diamond_extractor_pipe", "Diamond", "32 items/s"),
        ("logicraft:emerald_extractor_pipe", "Emerald", "64 items/s")])
    strip("pipe_types", [
        ("logicraft:connection_pipe", "Connection", "links pipes"),
        ("logicraft:routing_pipe", "Routing", "routes + relays"),
        ("logicraft:iron_supply_pipe", "Request", "pulls to stock"),
        ("logicraft:iron_provider_pipe", "Supply", "offers its items"),
        ("logicraft:iron_request_pipe", "Request", "terminal"),
        ("logicraft:iron_extractor_pipe", "Extractor", "pushes out"),
        ("logicraft:basic_pipe", "Basic", "default home"),
        ("logicraft:terminus_pipe", "Terminus", "overflow"),
        ("logicraft:iron_crafting_pipe", "Crafting", "drives crafters"),
        ("logicraft:redstone_pipe", "Redstone", "signals")], cols=5)
    strip("modular_pipes", [
        ("logicraft:modular_pipe_mk1", "Mk. I", "2 slots"),
        ("logicraft:modular_pipe_mk2", "Mk. II", "3 slots"),
        ("logicraft:modular_pipe_mk3", "Mk. III", "4 slots"),
        ("logicraft:modular_pipe_mk4", "Mk. IV", "5 slots")])
    strip("modules", [
        ("logicraft:supply_module", "Request", None), ("logicraft:provider_module", "Supply", None),
        ("logicraft:iron_extractor_module", "Extractor", "4 tiers"), ("logicraft:basic_module", "Basic", None),
        ("logicraft:polymorph_module", "Polymorph", None), ("logicraft:supply_mod_module", "Supply Mod", None),
        ("logicraft:crafting_module", "Crafting", None), ("logicraft:extension_module", "Extension", None),
        ("logicraft:power_module", "Power", None), ("logicraft:redstone_module", "Redstone", None),
        ("logicraft:redstone_logic_card", "Logic Card", None)], cols=4)
    flow("pipe_network", [
        ("minecraft:chest", "Chest", "full of items"),
        ("logicraft:iron_extractor_pipe", "Extractor", "pushes items out"),
        ("logicraft:routing_pipe", "Routing", "finds a home"),
        ("logicraft:iron_supply_pipe", "Request", "wants 64 stone"),
        ("minecraft:chest", "Chest", "gets stocked")])
    strip("recipe_memory_cards", [
        ("logicraft:recipe_memory_mk1", "Mk. I", "5 recipes"), ("logicraft:recipe_memory_mk2", "Mk. II", "9 recipes"),
        ("logicraft:recipe_memory_mk3", "Mk. III", "18 recipes"), ("logicraft:recipe_memory_mk4", "Mk. IV", "36 recipes")])
    strip("crafting_blocks", [
        ("logicraft:improved_crafting_grid", "Improved Grid", "18-slot buffer"),
        ("logicraft:autocrafter", "Autocrafter", "locked recipe"),
        ("logicraft:iron_crafting_pipe", "Crafting Pipe", "drives a crafter"),
        ("logicraft:crafting_module", "Crafting Module", "for Modular Pipes"),
        ("logicraft:recipe_memory_mk1", "Recipe Memory", "saves patterns")], cell_w=104)
    flow("fabricator_chain", [
        ("logicraft:pipe_fabricator", "Pipe Fabricator", "hand-crafted"),
        ("logicraft:module_fabricator", "Module Fabricator", "built in the above"),
        ("logicraft:supply_module", "Modules", "built in the Module Fab.")], ["builds", "builds"], gap=70)
    flow("crafting_chain", [
        ("logicraft:iron_request_pipe", "Request", "you ask for a craft"),
        ("logicraft:iron_crafting_pipe", "Crafting Pipe", "orders ingredients"),
        ("logicraft:improved_crafting_grid", "Improved Grid", "crafts the item"),
        ("logicraft:iron_request_pipe", "Network", "result is available")], ["want", "feeds", "result"], gap=50)

    # storage
    strip("storage_cards", [
        ("logicraft:storage_card_mk1", "Mk. I", "54 slots"), ("logicraft:storage_card_mk2", "Mk. II", "108 slots"),
        ("logicraft:storage_card_mk3", "Mk. III", "216 slots"), ("logicraft:storage_card_mk4", "Mk. IV", "432 slots"),
        ("logicraft:storage_card_mk5", "Mk. V", "864 slots")])
    flow("vault_install", [
        ("logicraft:storage_card_mk1", "Storage Card", "right-click"),
        ("logicraft:storage_vault", "Storage Vault", "items live on the card")], ["install"])

    # remote storage
    flow("remote_setup", [
        ("logicraft:remote_vault", "Remote Vault", "blank card in its slot"),
        ("logicraft:remote_key_card_linked", "Linked Key Card", "stamped with the vault"),
        ("logicraft:logistics_tablet", "Logistics Tablet", "up to 5 cards")], ["stamps", "place in"], gap=86)
    strip("remote_items", [
        ("logicraft:remote_key_card", "Key Card", "blank"), ("logicraft:remote_key_card_linked", "Key Card", "linked"),
        ("logicraft:logistics_tablet", "Logistics Tablet", "5 cards"), ("logicraft:paired_signal_key", "Paired Key", "signal toggle")])

    # power
    flow("power_network", [
        ("logicraft:logi_dynamo", "LogiDynamo", "or any RF source"),
        ("logicraft:power_controller", "Power Controller", "buffers 8,000 RF"),
        ("logicraft:routing_pipe", "Pipe network", "powers every transfer")], ["RF", "RF"], gap=76)
    flow("power_distribution", [
        ("logicraft:logi_dynamo", "RF source", "generator, battery..."),
        ("logicraft:power_converter", "Power Converter", "500 RF/t base"),
        ("logicraft:connection_pipe", "Conductive pipes", "carry the power"),
        ("logicraft:modular_pipe_mk1", "Modular Pipe", "with a Power module"),
        ("minecraft:redstone_block", "Machine", "any RF block")], ["RF", "", "", "RF"], gap=44)
    strip("power_upgrades", [
        ("logicraft:power_upgrade", "Iron", "+750 RF/t"), ("logicraft:gold_power_upgrade", "Gold", "+1,500 RF/t"),
        ("logicraft:diamond_power_upgrade", "Diamond", "+2,500 RF/t"), ("logicraft:emerald_power_upgrade", "Emerald", "+3,875 RF/t")])

    # redstone
    flow("redstone_channel", [
        ("logicraft:redstone_link", "Input Link", "reads a signal"),
        ("logicraft:signal_key", "Signal Key", "carries the channel"),
        ("logicraft:redstone_link", "Output Link", "emits the signal")], ["stamps", "follows"], gap=70)
    strip("redstone_items", [
        ("logicraft:redstone_link", "Redstone Link", "Input / Output"), ("logicraft:signal_key", "Signal Key", "a channel"),
        ("logicraft:paired_signal_key", "Paired Key", "2 on one channel"), ("logicraft:redstone_pipe", "Redstone Pipe", "per-side I/O"),
        ("logicraft:redstone_module", "Redstone Module", "AND / OR / XOR"), ("logicraft:redstone_logic_card", "Logic Card", "combine / split"),
        ("logicraft:mask_card", "Mask Card", "picks levels"), ("logicraft:redstone_upgrade", "Autocrafter Upgrade", "reports status")], cols=4, cell_w=110)


if __name__ == "__main__":
    sys.exit(main())
