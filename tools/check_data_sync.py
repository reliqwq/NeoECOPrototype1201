"""Check the ported data (advancements + item tags) against what this line actually registers.

Why this exists: the tree came from the 1.21.1 line, and every way it can drift is silent at runtime -
a lang key that no file has renders as the raw key, an item id that is not registered simply never
awards, and a tag whose members are all "required": false can be empty without any complaint at all.

Run:  python tools/check_data_sync.py
Exit 0 = every reference resolves. Exit 1 = the printed lines name what does not.
"""
import json
import gzip
import hashlib
import os
import re
import struct
import sys

# Snapshot of the 1.21.1 lines this guard pins the port against. Inlined so CI (which has
# no sibling checkout of the 1.21.1 repository) can run the same comparison locally does;
# refresh deliberately, by regenerating from the upstream lang files, never automatically.
REF_LANG_SNIPPET = {
    "zh_cn": {
        "card.neoecoprototype.expansion.crafting_busy": "当前主机存在任务，无法升级",
        "tooltip.neoecoprototype.singularity_rate": "效率：每 %2$s %1$s",
        "tooltip.neoecoprototype.singularity_rate_named": "%3$s 效率：每 %2$s %1$s",
        "tooltip.neoecoprototype.singularity_not_started": "尚未开始计数——装进驱动器才会开始",
        "tooltip.neoecoprototype.singularity_stock": "自产库存：%2$s × %1$s",
        "tooltip.neoecoprototype.singularity_total": "累计产出：%2$s × %1$s",
        "tooltip.neoecoprototype.singularity_elapsed": "累计时长：%1$s",
        "tooltip.neoecoprototype.singularity_elapsed_ticks": "  合计 %1$s 刻",
        "tooltip.neoecoprototype.singularity_shift_hint": "  按住 Shift 查看精确刻数",
        "item.neoecoprototype.pigmee_storage_cell.desc": "可以放入 ME 驱动器\n\n猪咪的肚子空空的\n好像能装很多东西\n“你好，我吃一点”",
        "item.neoecoprototype.pigmee_storage_matrix_housing.desc": "胆子肥嘟嘟的猪咪",
        "item.neoecoprototype.simplify_concrete_storage_cell.desc": "压缩艺术，不可拆卸",
        "item.neoecoprototype.all_items_creative_cell.desc": "仅创造模式。挂在驱动器上时，本模组与 eco 的每一件物品都能无限取出；它不收取任何存入，所以不会把别的矩阵里的东西吸走。",
        "item.neoecoprototype.pattern_generator.desc": "仅创造模式。右键获得最多 9 张编码样板，覆盖本模组与 eco 的配方；每次都会跳过背包里已有的，重复点击即可集齐整套。",
        "item.neoecoprototype.simplify_small_bulk_storage_cell.desc": "在工作台与扩展卡合成可升级为 10 类型",
        "item.neoecoprototype.simplify_storage_component_4m.desc": "是的，我是L4",
        "item.neoecoprototype.backup_drive.desc": "换下的部分备份在这里，右键可取出",
        "item.neoecoprototype.migration_drive_creative.desc": "蕴含研究系统的奥秘。",
        "item.neoecoprototype.not_implemented": "暂未实现",
        "item.neoecoprototype.fumo_doll_yang120_cpu.desc": "120 MiB 合成存储 · 120 并行",
        "item.neoecoprototype.simplify_crafting_unit.desc": "每方块提供16条并行线程",
        "item.neoecoprototype.simplify_stonecutting_assembler.desc": "基础拥有4倍并行（每周期最多执行4份）",
        "item.neoecoprototype.ec9_processor_assembler.desc": "拥有64并行（默认每周期最多执行64份）",
        "item.neoecoprototype.simplify_storage_interface.desc": "子系统通讯接口",
        "item.neoecoprototype.simplify_computation_interface.desc": "子系统通讯接口",
        "item.neoecoprototype.simplify_crafting_interface.desc": "子系统通讯接口",
        "item.neoecoprototype.simplify_structure_expansion_card.desc": "用于升级或扩建已成型的多方块主机。\n\n[Shift + 右键]\n- 结构未满：一键扩建至最大长度。\n- 结构已满：自动升档至 L9（需背包材料）。\n\n[升档规则]\n- 旧方块会打包进「备份驱动」（右键可取回）。\n- 新方块材料直接从背包扣除。\n\n[消耗]\n- 成功扩建/升档：消耗此卡，留下一个「空迁移驱动」。\n- 空迁移驱动可合成回本卡（1换1）。\n- 失败（材料不足）：不消耗此卡。",
        "card.neoecoprototype.expansion.bagged": "换下的部分已备份在这只驱动（%s 项），右键取出",
        "card.neoecoprototype.expansion.bagged_dropped": "连驱动都放不下：它掉在主机那一格上，不会消失",
        "card.neoecoprototype.expansion.upgraded": "已就地升到 %1$s：%2$s 格换了档，换下的部分备份在这只驱动里（右键取出），插着的存储矩阵与总线里的样板留在原位，通讯接口信息清空",
        "card.neoecoprototype.migration.upgraded": "[eco研究系统] 升格协议执行完毕。您的设备已完成重构，数据保护生效中。",
    },
    "en_us": {
        "card.neoecoprototype.expansion.crafting_busy": "This host has a task in progress; upgrade unavailable",
        "tooltip.neoecoprototype.singularity_rate": "Rate: %1$s per %2$s",
        "tooltip.neoecoprototype.singularity_rate_named": "%3$s: %1$s per %2$s",
        "tooltip.neoecoprototype.singularity_not_started": "Not counting yet - mount it in a drive to start",
        "tooltip.neoecoprototype.singularity_stock": "Grown stock: %2$s × %1$s",
        "tooltip.neoecoprototype.singularity_total": "Total grown: %2$s × %1$s",
        "tooltip.neoecoprototype.singularity_elapsed": "Counting for: %1$s",
        "tooltip.neoecoprototype.singularity_elapsed_ticks": "  %1$s ticks total",
        "tooltip.neoecoprototype.singularity_shift_hint": "  Hold Shift for the exact tick count",
        "item.neoecoprototype.pigmee_storage_cell.desc": "Can be placed in an ME Drive\n\nThe pigmee's belly is empty -\nit looks like it could hold anything.\n\"Hi, may I have a bite?\"",
        "item.neoecoprototype.pigmee_storage_matrix_housing.desc": "A pigmee with a chubby belly",
        "item.neoecoprototype.simplify_concrete_storage_cell.desc": "Compression art. Cannot be disassembled.",
        "item.neoecoprototype.all_items_creative_cell.desc": "Creative only. Mounted in a drive, it hands out every item from this mod and eco, without limit. It never stores anything, so nothing is drawn away from your other cells.",
        "item.neoecoprototype.pattern_generator.desc": "Creative only. Right-click to receive up to 9 encoded patterns for recipes from this mod and eco. Each click skips the patterns you already carry, so repeated clicks collect the full set.",
        "item.neoecoprototype.simplify_small_bulk_storage_cell.desc": "Craft with the expansion card in a crafting table to upgrade to 10 types",
        "item.neoecoprototype.simplify_storage_component_4m.desc": "Yes, I am L4",
        "item.neoecoprototype.backup_drive.desc": "The parts that were swapped out are backed up here - right-click to take them out.",
        "item.neoecoprototype.migration_drive_creative.desc": "It holds a secret of the research system.",
        "item.neoecoprototype.not_implemented": "Not implemented yet",
        "item.neoecoprototype.fumo_doll_yang120_cpu.desc": "120 MiB crafting storage · 120 co-processors",
        "item.neoecoprototype.simplify_crafting_unit.desc": "16 parallel threads per block",
        "item.neoecoprototype.simplify_stonecutting_assembler.desc": "4x base parallelism (up to 4 runs per cycle)",
        "item.neoecoprototype.ec9_processor_assembler.desc": "64 parallelism (up to 64 runs per cycle by default)",
        "item.neoecoprototype.simplify_storage_interface.desc": "Subsystem Communication Interface",
        "item.neoecoprototype.simplify_computation_interface.desc": "Subsystem Communication Interface",
        "item.neoecoprototype.simplify_crafting_interface.desc": "Subsystem Communication Interface",
        "item.neoecoprototype.simplify_structure_expansion_card.desc": "Upgrade or grow a formed multiblock host.\n\n[Shift + right-click]\n- Not built out: grow it to maximum length in one go.\n- Built out: upgrade to L9 on the spot (bring the parts).\n\n[Upgrade rules]\n- Old blocks go into a backup drive (right-click to take them out).\n- New blocks come straight out of your inventory.\n\n[Cost]\n- A successful grow or upgrade consumes this card and leaves an empty migration drive.\n- The empty drive crafts back into a card (one for one).\n- A refused click does not consume the card.",
        "card.neoecoprototype.expansion.bagged": "Swapped-out parts backed up in this drive (%s stack(s)) - right-click to take them out",
        "card.neoecoprototype.expansion.bagged_dropped": "Not even the drive fitted, so it was dropped on the host cell - it will not despawn",
        "card.neoecoprototype.expansion.upgraded": "Swapped up to %1$s in place: %2$s cell(s) changed tier, the parts that came out are backed up in this drive (right-click to take them out), mounted cells and stored patterns stayed where they were, and the machine interface lost its settings",
        "card.neoecoprototype.migration.upgraded": "[eco Research System] Ascension protocol complete. Your device has been reconstructed. Data protection is active.",
    },
}
NS = "neoecoprototype1201"
RES = os.path.join(os.path.dirname(os.path.dirname(os.path.abspath(__file__))), "src", "main", "resources")
ADV_DIR = os.path.join(RES, "data", NS, "advancements")
TAG_DIR = os.path.join(RES, "data", NS, "tags", "items")
LANG_DIR = os.path.join(RES, "assets", NS, "lang")
ASSET_DIR = os.path.join(RES, "assets", NS)

problems = []
JAVA_DIR = os.path.join(os.path.dirname(RES), "java", "cn", "dancingsnow", NS)
COLD_JAVA = os.path.join(JAVA_DIR, "registration", "ColdContent.java")
COLD_TEXT = open(COLD_JAVA, encoding="utf-8").read() if os.path.isfile(COLD_JAVA) else ""
# Keep the registry spaces distinct: a LiquidBlock has no BlockItem, and source/flowing fluid ids
# are not items. Translations alone must never manufacture a container or a fluid registration.
COLD_REGISTRATIONS = {
    kind: re.findall(r'\b' + kind + r'\.register\(\s*"([a-z0-9_]+)"', COLD_TEXT)
    for kind in ("BLOCKS", "ITEMS", "FLUIDS", "FLUID_TYPES")
}
COLD_BLOCKS = {NS + ":" + name for name in COLD_REGISTRATIONS["BLOCKS"]}
COLD_ITEMS = {NS + ":" + name for name in COLD_REGISTRATIONS["ITEMS"]}
FLUID_IDS = {NS + ":" + name for name in COLD_REGISTRATIONS["FLUIDS"]}
# Mirrors 1.21.1's GRETTE_FULL_BUILDING_FAMILY = false art-review toggle: five decorative variants
# are staged out of registration, tags, creative tab and recipes, while their lang/art stay on disk.
GRETTE_STAGED = {
    "grette_cut_crystal_block", "grette_cut_crystal_slab", "grette_cut_crystal_stairs",
    "grette_cut_crystal_wall", "grette_pillar", "grette_pillar_slab", "grette_pillar_stairs",
    "grette_pillar_wall", "grette_crystal_bricks", "grette_crystal_brick_slab",
    "grette_crystal_brick_stairs", "grette_crystal_brick_wall",
    "grette_chiseled_crystal_block", "grette_chiseled_crystal_slab",
    "grette_chiseled_crystal_stairs", "grette_chiseled_crystal_wall",
    "grette_smooth_crystal_block", "grette_smooth_crystal_slab",
    "grette_smooth_crystal_stairs", "grette_smooth_crystal_wall",
}


def registered_ids():
    """Ids this line ships, read from its own lang file: a block or item without a name is already a bug."""
    ids = set()
    for loc in ("zh_cn", "en_us"):
        for key in json.load(open(os.path.join(LANG_DIR, loc + ".json"), encoding="utf-8")):
            m = re.match(r"^(?:block|item)\." + NS + r"\.([a-z0-9_]+)$", key)
            if m:
                ids.add(NS + ":" + m.group(1))
    # item.<ns>.not_implemented is a tooltip line for withheld items, not a registered item.
    return (((ids - COLD_BLOCKS) | COLD_ITEMS) - {NS + ":" + x for x in GRETTE_STAGED}
            - {NS + ":not_implemented"})


OURS = registered_ids()


def integration_registers():
    """Registration calls living under integration/**, which only run when an optional mod is loaded.

    Two shapes: a whole id in one literal, and a literal prefix the code concatenates a size onto. The
    subfolder names the mod that gates it, which is what the recipe conditions have to agree with.
    """
    root = os.path.join(os.path.dirname(RES), "java")
    exact, prefixes = {}, {}
    for folder, _, files in os.walk(root):
        parts = folder.split(os.sep)
        if "integration" not in parts:
            continue
        index = parts.index("integration")
        if index + 1 >= len(parts):
            # Files sitting directly under integration/ name no mod, so nothing registered there could be
            # gated by one. Skip rather than invent an id: an invented one would pass the condition rule.
            continue
        modid = parts[index + 1]
        for name in files:
            if not name.endswith(".java"):
                continue
            text = open(os.path.join(folder, name), encoding="utf-8").read()
            for found in re.finditer(r'\.register\(\s*"([a-z0-9_]+)"(\s*\+)?', text):
                (prefixes if found.group(2) else exact)[found.group(1)] = modid
    return exact, prefixes


EXACT, PREFIXES = integration_registers()


def gated_by(member):
    """The mod id a member needs, or None when this line registers it unconditionally.

    Two answers, in order: an id this line registers under integration/<modid>/ is gated by that mod,
    and any id whose NAMESPACE is another mod's needs that mod - Forge 1.20.1 throws on the unknown id
    whatever namespace it wears, so ars_nouveau:source_gem gates on ars_nouveau exactly the way a
    mekansim barrel does. The namespaces this line ships unconditionally are the hard trio: ours,
    minecraft and ae2, plus neoecoae (a hard dependency whose gated items we never name in recipes)."""
    ns, _, path = member.partition(":")
    if path in EXACT:
        return EXACT[path]
    for prefix, modid in PREFIXES.items():
        if path.startswith(prefix):
            return modid
    if ns in (NS, "minecraft", "ae2", "neoecoae"):
        return None
    return ns


def is_gated(member):
    return gated_by(member) is not None

# ids proven by the recipe files this line ships (recipes/ plus recipes/disassembly/), which the game
# loads clean: every ingredient and output in them resolves.
PROVEN = set()
RECIPE_FILES = 0
for here, _, files in os.walk(os.path.join(RES, "data", NS, "recipes")):
    for name in files:
        if not name.endswith(".json"):
            continue
        RECIPE_FILES += 1
        text = open(os.path.join(here, name), encoding="utf-8").read()
        PROVEN |= set(re.findall(r'"([a-z0-9_.-]+:[a-z0-9_./-]+)"', text))

LANG_KEYS = {}
for loc in ("zh_cn", "en_us"):
    LANG_KEYS[loc] = set(json.load(open(os.path.join(LANG_DIR, loc + ".json"), encoding="utf-8")))


def check_id(where, raw):
    # Guide-only block with no BlockItem: the guide scene uses <Block id=...>, but it has no item for
    # Guideme's ItemIndex, so it must stay out of lang and item_ids (and therefore out of OURS).
    guide_only = {NS + ":workstation_preview"}
    if not re.match(r"^[a-z0-9_.-]+:[a-z0-9_./-]+$", raw):
        problems.append(f"{where}: not an id: {raw!r}")
    elif raw.startswith(NS + ":") and raw not in OURS | COLD_BLOCKS | FLUID_IDS | guide_only and raw not in PROVEN:
        problems.append(f"{where}: {raw} is not registered on this line")


def check_texture(where, raw):
    if not raw.startswith(NS + ":"):
        return
    path = os.path.join(ASSET_DIR, raw.split(":", 1)[1])
    if not os.path.isfile(path):
        problems.append(f"{where}: texture file missing: {raw}")


def check_node(where, node):
    # Forge 1.20.1 does not read an inline condition key on an advancement: it reads the wrapper shape
    # {"advancements":[{"conditions":[...],"advancement":{...}}]} (ConditionalAdvancement.processConditional,
    # the only caller of the "advancements"/"conditions"/"advancement" strings). A file that arrives from
    # 1.21.1 with "neoforge:conditions" therefore loads unconditionally here, silently: the node appears in
    # the tree and its criterion names an item that is not registered when the optional mod is absent.
    for key in list(node):
        if key.startswith("neoforge:"):
            problems.append(f"{where}: {key} is 1.21's inline condition key - Forge 1.20.1 ignores it, so "
                            f"the node loads unconditionally; wrap it in "
                            f"\"advancements\": [{{\"conditions\": [...], \"advancement\": ...}}]")
    if "advancements" in node:
        for i, entry in enumerate(node["advancements"]):
            for cond in entry.get("conditions", []):
                cond_type = cond.get("type", "")
                if cond_type and not cond_type.startswith("forge:"):
                    problems.append(f"{where}[{i}]: not a Forge 1.20.1 condition type: {cond_type}")
            check_node(where + "[" + str(i) + "]", entry.get("advancement", {}))
        return
    for key, value in walk_strings(node):
        if key == "translate":
            for loc in LANG_KEYS:
                if value not in LANG_KEYS[loc]:
                    problems.append(f"{where}: lang key absent from {loc}.json: {value}")
        elif key in ("icon", "item") and ":" in value:
            check_id(where + "." + key, value)
        elif key == "background":
            check_texture(where, value)
    icon = node.get("display", {}).get("icon", {})
    if "id" in icon:
        problems.append(f"{where}: display.icon still uses 1.21's 'id'; Forge 1.20.1 reads 'item'")
    parent = node.get("parent")
    if parent and parent.startswith(NS + ":"):
        target = parent.split(":", 1)[1]
        if not os.path.isfile(os.path.join(ADV_DIR, target + ".json")):
            problems.append(f"{where}: parent {parent} is not among the ported files")
    for crit_name, crit in node.get("criteria", {}).items():
        for entry in crit.get("conditions", {}).get("items", []):
            if "items" in entry:
                if not entry["items"]:
                    problems.append(f"{where}/{crit_name}: criterion matches no item at all")
                for value in entry["items"]:
                    check_id(f"{where}/{crit_name}", value)
            elif "tag" in entry:
                tag_file = os.path.join(TAG_DIR, entry["tag"].split(":", 1)[1] + ".json")
                if not os.path.isfile(tag_file):
                    problems.append(f"{where}/{crit_name}: tag file missing: {entry['tag']}")


def walk_strings(value, key=""):
    if isinstance(value, dict):
        for k, v in value.items():
            if isinstance(v, str):
                yield k, v
            else:
                yield from walk_strings(v, k)
    elif isinstance(value, list):
        for v in value:
            yield from walk_strings(v, key)
    elif isinstance(value, str):
        yield key, value


GUIDE_DIR = os.path.join(RES, "assets", NS, "ae2guide")
FOREIGN_NS = re.compile(r"(?<!1201)\bneoecoprototype[:.]")
# Only the palette holds block states, and every string in NBT is preceded by its own uint16 length, so
# a palette name is readable without a full parser: TAG_String (0x08) + the four bytes of the key "Name"
# + length + payload. Other namespaces may legitimately appear there - the capture is a world snapshot.
NAME_TAG = re.compile(rb"\x08\x00\x04Name")


def scene_palette(raw):
    out = []
    for found in NAME_TAG.finditer(raw):
        start = found.end()
        if start + 2 > len(raw):
            break
        length = struct.unpack(">H", raw[start:start + 2])[0]
        value = raw[start + 2:start + 2 + length]
        if len(value) == length and b":" in value:
            out.append(value.decode("utf-8", "replace"))
    return out


def check_scene(where, raw):
    """Every block a shipped scene names has to exist on this line, or the picture loses it in silence.

    guideme's structure reader turns an unregistered id into air: the page still opens, the frame is just
    missing its shell. That is how both the crafting and the computation pictures came to show nothing but
    the host block on 2026-11-02 - those two captures were taken in the 1.21.1 line's world, so all of
    their blocks named `neoecoprototype:`, a namespace this line never registers. A structure file keeps
    its ids as binary strings, so nothing in the page text could have shown this.
    """
    palette = scene_palette(raw)
    ours = 0
    for member in palette:
        if not member.startswith(NS + ":"):
            continue
        ours += 1
        if member not in OURS and member not in PROVEN:
            problems.append(f"{where}: {member} is in the palette but this line does not register it, "
                            "so the reader draws air where that block stood")
    foreign = [member for member in palette if FOREIGN_NS.search(member)]
    if foreign:
        problems.append(f"{where}: {len(foreign)} palette blocks name the other line's namespace "
                        f"({sorted(set(foreign))[:3]}...) - the whole picture loses them")
    if not ours:
        problems.append(f"{where}: the palette names no block of ours at all - an empty capture")
    return ours


def check_pages():
    """Every id, page link and scene a guide page names has to exist here, in both languages.

    Also the item -> page index: guideme builds it from each page's item_ids block, so an id that no page
    claims is an item the reader cannot look up, and an id two pages claim lands on whichever page guideme
    happened to read last. Both are silent in-game, so they are asserted here.
    """
    langs = {}
    claims = {}
    referenced_scenes = set()
    for sub, folder in (("", os.path.join(GUIDE_DIR, NS + "_intro")),
                        ("_zh_cn", os.path.join(GUIDE_DIR, "_zh_cn", NS + "_intro"))):
        if not os.path.isdir(folder):
            problems.append(f"guide: missing folder {folder}")
            continue
        langs[sub] = {f for f in os.listdir(folder) if f.endswith(".md")}
        for page in sorted(langs[sub]):
            text = open(os.path.join(folder, page), encoding="utf-8").read()
            where = f"{sub or 'en'}/{page}"
            for raw in re.findall(r'id="([a-z0-9_.-]+:[a-z0-9_.-]+)"', text):
                check_id(where, raw)
            for raw in re.findall(r"^\s*-\s+([a-z0-9_.-]+:[a-z0-9_.-]+)\s*$", text, re.M):
                check_id(where + " item_ids", raw)
                if raw.startswith(NS + ":"):
                    claims.setdefault(sub, {}).setdefault(raw, []).append(page)
            icon = re.search(r"^\s*icon:\s*(\S+)\s*$", text, re.M)
            if icon:
                check_id(where + " icon", icon.group(1))
            for target in re.findall(r"\]\(([a-z0-9_]+\.md)\)", text):
                if target not in langs[sub]:
                    problems.append(f"{where}: links to a page this line does not ship: {target}")
            for src in re.findall(r'<ImportStructure src="([^"]+)"', text):
                # Resolved against the guide root, not the page: eco 20.5.3 ships one ae2guide/scenes/ and
                # its _zh_cn pages carry the same "../scenes/x.nbt" string, so the folder is shared.
                path = os.path.join(GUIDE_DIR, "scenes", os.path.basename(src))
                referenced_scenes.add(os.path.basename(src))
                if not os.path.isfile(path):
                    problems.append(f"{where}: scene missing: {src}")
            parent = re.search(r"^\s*parent:\s*(\S+)\s*$", text, re.M)
            if parent and NS + "_intro" in parent.group(1):
                target = parent.group(1).rsplit("/", 1)[-1]
                if target != "index.md" and target not in langs[sub]:
                    problems.append(f"{where}: navigation.parent page not shipped: {target}")
            # The three KubeJS builder types are deliberately named neoecoprototype:* on both lines
            # (the 1.21.1 family allocation, per reliqwq 2026-11-22): a script written against the
            # 1.21.1 docs runs unchanged here. Strip them before the foreign-namespace scan.
            scan = re.sub(r"neoecoprototype:(?:storage_matrix|infinite_storage_matrix|eco_supply_cell)",
                          "", text)
            for leak in FOREIGN_NS.findall(scan):
                problems.append(f"{where}: still names the other line's namespace")
    for sub, per_page in sorted(claims.items()):
        label = "guide/" + (sub or "en")
        for raw, pages in sorted(per_page.items()):
            if len(pages) > 1:
                problems.append(f"{label}: {raw} is claimed by {len(pages)} pages "
                                f"({sorted(set(pages))}) - the item index can only point at one")
        for raw in sorted(OURS - set(per_page)):
            problems.append(f"{label}: {raw} is registered but claimed by no page - the book's item"
                            " index has nothing to open for it")
    if len(claims) == 2 and set(claims[""]) != set(claims["_zh_cn"]):
        problems.append("guide: the two languages claim different item sets: "
                        + str(sorted(set(claims[""]) ^ set(claims["_zh_cn"]))[:6]))
    # The workstation upgrade card's 3D preview is built from inline <Block> tags (no BlockItem, no .nbt
    # scene), so sync_guide.py must allow our guide-only block id there in both languages.
    for sub, texts in langs.items():
        page = texts and open(os.path.join(GUIDE_DIR, sub, NS + "_intro",
                                           "processor_assembler.md"), encoding="utf-8").read()
        if page and page.count('<Block id="' + NS + ':workstation_preview"') < 12:
            problems.append(f"guide/{sub or 'en'}/processor_assembler.md: workstation preview "
                            "scene lost its inline <Block> tags")
    scenes_dir = os.path.join(GUIDE_DIR, "scenes")
    scene_ids = 0
    if os.path.isdir(scenes_dir):
        for name in sorted(f for f in os.listdir(scenes_dir)
                           if f.endswith(".nbt") and f not in referenced_scenes):
            problems.append(f"guide/scenes/{name}: shipped but no page imports it")
        for name in sorted(f for f in os.listdir(scenes_dir) if f.endswith(".nbt")):
            scene_ids += check_scene("guide/scenes/" + name, gzip.decompress(
                open(os.path.join(scenes_dir, name), "rb").read()))
    print(f"guide: {len(claims.get('', {}))} of {len(OURS)} ids claimed, "
          f"{len(referenced_scenes)} scenes imported, {scene_ids} block ids of ours inside them")
    if len(langs) == 2 and langs[""] != langs["_zh_cn"]:
        problems.append("guide: the two languages ship different page sets: "
                        f"{sorted(langs[''] ^ langs['_zh_cn'])}")


RECIPE_DIR = os.path.join(RES, "data", NS, "recipes")
DATA_DIR = os.path.join(RES, "data", NS)
# Keys whose string value is an item / tag / block id, in the data formats this line ships.
ID_KEYS = ("item", "tag", "name", "id", "items", "fluid")
DISASSEMBLY_DIR = os.path.join(RECIPE_DIR, "disassembly")
DISASSEMBLY_TYPE = "neoecoae:storage_cell_disassembly"
# The infinite matrix is the punchline of a joke, not an oversight: 1.21.1 ships no disassembly for it
# either, and the cell itself hands the player ten seconds of blindness for trying.
# The two small-bulk expansions are the other kind of deliberate: the card is spent turning a base cell
# into them, and a disassembly back to housing + 1M component would quietly un-spend it. 1.21.1 leaves
# them un-takable for the same reason, and its guide page warns the player before they craft one.
# The three growing cells (singularity / sky stone dust / source) are OUT OF CELL_ID on purpose, per
# reliqwq's call on 2026-11-21: they ship no disassembly here, so the guide pages claim none. 1.21.1
# DOES ship those three tables - do not re-import them on a sync, and re-extend CELL_ID together with
# new tables if the design ever changes.
UNDISASSEMBLABLY = {NS + ":pigmee_portable_storage_cell",
                    NS + ":simplify_concrete_storage_cell",
                    NS + ":simplify_small_bulk_storage_cell_expanded",
                    NS + ":simplify_small_bulk_fluid_storage_cell_expanded"}
CELL_ID = re.compile(r"(prototype_item_cell_[a-z0-9]+|.*_storage_cell(_[a-z0-9]+)?)$")
NBT_COPY_TYPE = NS + ":nbt_copy_shapeless"
NBT_COPY_UPGRADES = {
    "simplify_small_bulk_storage_cell_expanded.json":
        (NS + ":simplify_small_bulk_storage_cell",
         NS + ":simplify_small_bulk_storage_cell_expanded"),
    "simplify_small_bulk_fluid_storage_cell_expanded.json":
        (NS + ":simplify_small_bulk_fluid_storage_cell",
         NS + ":simplify_small_bulk_fluid_storage_cell_expanded"),
}


def member_ids(node):
    """Our own ids named inside a recipe, skipping the recipe type.

    The "type" field is a RecipeType/serializer id, not an item: our assembler's seven recipes name
    neoecoprototype1201:processor_assembler there, and that entry is registered by a DeferredRegister, so
    it has no lang key and would never pass a membership test against items.
    """
    found = set()
    if isinstance(node, dict):
        for key, item in node.items():
            if key == "type":
                continue
            found |= member_ids(item)
    elif isinstance(node, list):
        for entry in node:
            found |= member_ids(entry)
    elif isinstance(node, str) and node.startswith(NS + ":"):
        found.add(node)
    return found


def all_ids(node):
    """Every namespaced id a recipe names, third-party ones included.

    The gating walk uses this: Forge 1.20.1 throws on an unknown id whatever namespace it wears, so
    ars_nouveau:source_gem inside a pedestal list needs ars_nouveau exactly the way our own gated ids
    need theirs. The membership test above keeps walking our namespace only - that test is about ids
    this line registers, not about the whole world's.
    """
    found = set()
    if isinstance(node, dict):
        for key, item in node.items():
            if key in ("type", "tag"):
                # "type" is a serializer id, not an item; "tag" is a tag reference, and forge:* tags
                # are not mod-gated anything.
                continue
            found |= all_ids(item)
    elif isinstance(node, list):
        for entry in node:
            found |= all_ids(entry)
    elif isinstance(node, str) and re.match(r"^[a-z0-9_]+:[a-z0-9_/.\-]+$", node):
        found.add(node)
    return found


def check_recipes():
    """Check recipe ids, Forge conditional wrappers and storage-cell disassembly coverage.

    Forge 1.20.1 only evaluates optional-mod conditions through the forge:conditional serializer. A
    namespaced condition field attached to an ordinary recipe is ignored, and the recipe then fails on
    any item registered only while an optional mod is present.
    """
    for folder, label in ((root, "recipes/" + os.path.relpath(root, RECIPE_DIR).replace(os.sep, "/"))
                          for root, _, _ in os.walk(RECIPE_DIR)):
        if not os.path.isdir(folder):
            problems.append(f"{label}: folder missing")
            continue
        for name in sorted(f for f in os.listdir(folder) if f.endswith(".json")):
            path = os.path.join(folder, name)
            data = json.load(open(path, encoding="utf-8"))
            text = json.dumps(data, ensure_ascii=False)
            # Every id in our own namespace inside a recipe has to be an item this line registers with a
            # name. PROVEN is built out of these very files, so it cannot vouch for them: a result that
            # names the other line's id is a parse error in-game and passed this check unnoticed once.
            for key, member in walk_strings(data):
                if key in ("type", "tag") or not member.startswith(NS + ":"):
                    continue
                # AAE's output CompoundTag and our fluid_result both spell a fluid id as "id".
                allowed = FLUID_IDS if key == "fluid" or (key == "id" and member in FLUID_IDS) else OURS
                if member not in allowed:
                    problems.append(f"{label}/{name}: {member} is not a registered "
                                    f"{'fluid' if key == 'fluid' else 'item'} on this line"
                                    " - the game drops the recipe")
            mods = {gated_by(member) for member in all_ids(data)}
            mods.discard(None)
            # A mod-specific recipe serializer (mekanism:crushing, advanced_ae:reaction, ae2cs:...,
            # ae2lt:...) needs the same forge:mod_loaded guard even when every ingredient is ours.
            serializer = (data["recipes"][0]["recipe"] if data.get("type") == "forge:conditional"
                          else data).get("type", "")
            type_ns = serializer.split(":", 1)[0]
            if type_ns not in ("minecraft", "forge", NS, "neoecoae", "ae2"):
                mods.add(type_ns)
            entries = data.get("recipes", []) if data.get("type") == "forge:conditional" else []
            declared = {condition.get("modid")
                        for entry in entries
                        for condition in entry.get("conditions", [])
                        if condition.get("type") == "forge:mod_loaded"}
            if "forge:conditions" in data:
                problems.append(f"{label}/{name}: has ignored top-level \"forge:conditions\"; wrap it"
                                " with type \"forge:conditional\"")
            if data.get("type") == "forge:conditional":
                if not entries or any(not isinstance(entry, dict)
                                      or not isinstance(entry.get("conditions"), list)
                                      or not isinstance(entry.get("recipe"), dict)
                                      for entry in entries):
                    problems.append(f"{label}/{name}: malformed forge:conditional wrapper")
            elif mods:
                problems.append(f"{label}/{name}: names gated ids {sorted(mods)} outside a"
                                " forge:conditional wrapper - Forge 1.20.1 will parse them unconditionally")
            if mods - declared:
                problems.append(f"{label}/{name}: names gated ids {sorted(mods - declared)} without"
                                f" a mod_loaded condition - Forge 1.20.1 throws on the unknown item")
            if declared - mods:
                problems.append(f"{label}/{name}: gated on {sorted(declared - mods)} but every id it"
                                " names registers unconditionally")
            if folder != DISASSEMBLY_DIR and DISASSEMBLY_TYPE in text:
                problems.append(f"{label}/{name}: disassembly belongs under recipes/disassembly")

    registration = open(os.path.join(JAVA_DIR, "Registration.java"), encoding="utf-8").read()
    if 'register("nbt_copy_shapeless"' not in registration:
        problems.append("recipes: nbt_copy_shapeless serializer is not registered")
    for name, (source, result) in NBT_COPY_UPGRADES.items():
        path = os.path.join(RECIPE_DIR, name)
        data = json.load(open(path, encoding="utf-8"))
        recipe = (data["recipes"][0]["recipe"] if data.get("type") == "forge:conditional"
                  else data)
        where = "recipes/" + name
        if recipe.get("type") != NBT_COPY_TYPE:
            problems.append(f"{where}: upgrade must use {NBT_COPY_TYPE} so the cell NBT survives")
        ingredients = recipe.get("ingredients", [])
        if (len(ingredients) != 2
                or ingredients[0].get("item") != source
                or ingredients[1].get("item") != NS + ":simplify_small_bulk_expansion_card"
                or recipe.get("result", {}).get("item") != result
                or type(recipe.get("copy_nbt_from")) is not int
                or recipe["copy_nbt_from"] != 0):
            problems.append(f"{where}: expected base cell + expansion card -> expanded cell,"
                            " copying NBT from ingredient 0")

    cells = {member for member in OURS if CELL_ID.search(member)}
    shipped = {name[:-5] for name in os.listdir(DISASSEMBLY_DIR)
               if name.endswith(".json")} if os.path.isdir(DISASSEMBLY_DIR) else set()
    for cell in sorted(cells - UNDISASSEMBLABLY):
        if cell.split(":", 1)[1] not in shipped:
            problems.append(f"recipes/disassembly: {cell} has no disassembly file - a matrix the player "
                            "cannot take apart loses the housing and the component both")
    for name in sorted(shipped):
        cell = NS + ":" + name
        if cell not in cells:
            problems.append(f"recipes/disassembly/{name}.json: names no storage cell this line registers")
        elif cell in UNDISASSEMBLABLY:
            problems.append(f"recipes/disassembly/{name}.json: the infinite matrix is meant to be"
                            " undisassemblable")
    for name in sorted(shipped):
        data = json.load(open(os.path.join(DISASSEMBLY_DIR, name + ".json"), encoding="utf-8"))
        recipe = (data["recipes"][0]["recipe"] if data.get("type") == "forge:conditional"
                  else data)
        if recipe.get("type") != DISASSEMBLY_TYPE:
            problems.append(f"recipes/disassembly/{name}.json: type {recipe.get('type')} is not this"
                            f" line's disassembly recipe ({DISASSEMBLY_TYPE} - AE2's own id arrived with"
                            " the 1.21 generation)")
        for entry in recipe.get("cell_disassembly_items", []):
            if "id" in entry:
                problems.append(f"recipes/disassembly/{name}.json: output uses 1.21's 'id';"
                                " eco 20.5.3 reads 'item'")
                continue
            check_id(f"recipes/disassembly/{name}", entry["item"])
    print(f"recipes: {len(cells)} storage cells, {len(shipped)} disassembly tables,"
          f" {len(NBT_COPY_UPGRADES)} NBT-preserving upgrades")


# Common materials must enter recipes through a tag, not a single hard-coded item: that is what lets
# GregTech CEu's own certus quartz / redstone / glowstone / iron feed the same recipes. The `forge:`
# tags come from Forge 1.20.1 itself (dusts/glowstone, dusts/redstone, ingots/iron) and AE2 15.4.10
# (gems/certus_quartz, dusts/certus_quartz, dusts/fluix, dusts/ender_pearl); this line ships `c:`
# aliases on top of them with required:false gtceu: bridges, the shape set by c:ingots/aluminum.json.
MATERIAL_TAGS = {
    "ae2:certus_quartz_crystal": "c:gems/certus_quartz",
    "ae2:certus_quartz_dust": "c:dusts/certus_quartz",
    "minecraft:glowstone_dust": "c:dusts/glowstone",
    "minecraft:redstone": "c:dusts/redstone",
    "minecraft:iron_ingot": "c:ingots/iron",
    "ae2:fluix_dust": "c:dusts/fluix",
    "ae2:ender_dust": "c:dusts/ender_pearl",
}
GT_BRIDGES = {
    "c:gems/certus_quartz": "gtceu:certus_quartz_gem",
    "c:dusts/certus_quartz": "gtceu:certus_quartz_dust",
    "c:dusts/glowstone": "gtceu:glowstone_dust",
    "c:dusts/redstone": "gtceu:redstone_dust",
    "c:ingots/iron": "gtceu:iron_ingot",
    "c:ingots/aluminum": "gtceu:aluminium_ingot",
}
# Forge 1.20.1 has no built-in c: tags; these are supplied by an optional mod (Mekanism's powder snow).
EXTERNAL_C_TAGS = {"c:powder_snow"}


def check_material_tags():
    """Keep common-material recipe inputs tag-based and their optional GT bridges intact."""
    c_tag_dir = os.path.join(RES, "data", "c", "tags", "items")
    used = set()

    def ingredients(node, in_result=False):
        if isinstance(node, dict):
            tag = node.get("tag")
            if isinstance(tag, str):
                used.add(tag)
            item = node.get("item")
            if isinstance(item, str) and not in_result and item in MATERIAL_TAGS:
                problems.append(f"recipes: hard-coded common material {item} - "
                                f"use tag {MATERIAL_TAGS[item]}")
            for key, value in node.items():
                ingredients(value, in_result or key == "result")
        elif isinstance(node, list):
            for value in node:
                ingredients(value, in_result)

    for folder, _, files in os.walk(RECIPE_DIR):
        for name in sorted(f for f in files if f.endswith(".json")):
            ingredients(json.load(open(os.path.join(folder, name), encoding="utf-8")))

    shipped = set()
    for folder, _, files in os.walk(c_tag_dir):
        for name in sorted(f for f in files if f.endswith(".json")):
            path = os.path.join(folder, name)
            tag_id = "c:" + os.path.relpath(path, c_tag_dir).replace(os.sep, "/")[:-5]
            shipped.add(tag_id)
            data = json.load(open(path, encoding="utf-8"))
            label = "data/" + tag_id[2:] + ".json"
            if data.get("replace"):
                problems.append(f"{label}: replace=true clobbers other mods' c: entries")
            entries = {}
            for entry in data.get("values", []):
                member, required = ((entry["id"], entry.get("required", True))
                                    if isinstance(entry, dict) else (entry, True))
                entries[member] = required
                if member.startswith("gtceu:") and required:
                    problems.append(f"{label}: GT bridge {member} must be required:false"
                                    " so packs without GTCEu load the tag")
            expected = GT_BRIDGES.get(tag_id)
            if expected and entries.get(expected, True) is not False:
                problems.append(f"{label}: missing optional GT bridge {expected}"
                                " (required:false)")
    for tag in sorted(set(MATERIAL_TAGS.values()) | (used - EXTERNAL_C_TAGS)):
        if tag.startswith("c:") and tag not in shipped:
            problems.append(f"recipes: c: tag {tag} has no file under data/c/tags/items/"
                            " - Forge 1.20.1 ships no built-in c: tags")
    green = os.path.join(RECIPE_DIR, "simplify_green_crystal_matrix.json")
    green_keys = json.load(open(green, encoding="utf-8"))["key"]
    if any("tag" not in entry for entry in green_keys.values()):
        problems.append("recipes/simplify_green_crystal_matrix.json: every key must be a tag"
                        " so GT's certus quartz can craft the green crystal matrix")
    print(f"material tags: {len(shipped)} c: tags shipped, {len(used)} tags used in recipes,"
          f" {len(GT_BRIDGES)} optional GT bridges")


def check_l1_energy_cell():
    """Keep the standalone L1 battery and its 200k subsystem capacity aligned with the 1.21.1 line."""
    tier = open(os.path.join(JAVA_DIR, "api", "SimplifyTier.java"), encoding="utf-8").read()
    if "L1(0, 1L << 20, 200_000L," not in tier:
        problems.append("SimplifyTier: L1 energy cell capacity must be 200_000L")
    reg = open(os.path.join(JAVA_DIR, "registration", "ModRegistration.java"), encoding="utf-8").read()
    if ('registerCell("l1_energy_cell"' not in reg
            or "L1_ENERGY_CELL_CAPACITY = 100_000.0" not in reg):
        problems.append("ModRegistration: l1_energy_cell must be a standalone 100,000 AE EnergyCellBlock")
    cell = os.path.join(RECIPE_DIR, "l1_energy_cell.json")
    sub = os.path.join(RECIPE_DIR, "simplify_energy_cell.json")
    data = json.load(open(cell, encoding="utf-8"))
    if (data.get("pattern") != ["ABA", "BCB", "ABA"]
            or data.get("result") != {"item": NS + ":l1_energy_cell", "count": 1}
            or data.get("key", {}).get("B") != {"item": "minecraft:glass"}
            or data.get("key", {}).get("C") != {"item": NS + ":simplify_storage_casing"}):
        problems.append("recipes/l1_energy_cell.json: expected ABA/BCB/ABA -> 1 with glass and"
                        " simplify_storage_casing")
    data = json.load(open(sub, encoding="utf-8"))
    if (data.get("pattern") != ["DED", "BRB", "DED"]
            or data.get("result") != {"item": NS + ":simplify_energy_cell", "count": 1}
            or data.get("key", {}).get("E") != {"item": NS + ":l1_energy_cell"}
            or data.get("key", {}).get("B") != {"item": "minecraft:glass"}):
        problems.append("recipes/simplify_energy_cell.json: expected DED/BRB/DED -> 1 consuming"
                        " l1_energy_cell and glass")
    crafted = json.load(open(os.path.join(RECIPE_DIR, "simplify_crafting_parallel_core.json"),
                             encoding="utf-8"))
    computed = json.load(open(os.path.join(RECIPE_DIR, "simplify_computation_parallel_core.json"),
                              encoding="utf-8"))
    if crafted["result"]["count"] != 1 or computed["result"]["count"] != 4:
        problems.append("parallel core recipes: crafting unit must yield 1 and computation core 4")
    if (computed.get("pattern") != ["ABA", "CDC", "ABA"]
            or computed.get("key", {}).get("A") != {"item": NS + ":simplify_crafting_unit"}):
        problems.append("simplify_computation_parallel_core.json: expected ABA/CDC/ABA around"
                        " simplify_crafting_unit")
    for family in ("computation", "storage", "crafting"):
        path = os.path.join(RECIPE_DIR, f"simplify_{family}_network_interface.json")
        if NS + ":simplify_powered_me_interface" not in json.dumps(json.load(open(path, encoding="utf-8"))):
            problems.append(f"recipes/simplify_{family}_network_interface.json: missing"
                            " simplify_powered_me_interface ingredient")
    state = json.load(open(os.path.join(BLOCKSTATE_DIR, "l1_energy_cell.json"), encoding="utf-8"))
    variants = state.get("variants", {})
    if set(variants) != {f"fullness={i}" for i in range(5)} or any(
            variants[f"fullness={i}"]["model"] != f"{NS}:block/l1_energy_cell/cell_{i}"
            for i in range(5)):
        problems.append("blockstates/l1_energy_cell.json: expected five fullness variants naming our models")
    base = json.load(open(os.path.join(MODEL_DIR, "block", "l1_energy_cell", "cell_base.json"),
                          encoding="utf-8"))
    lit = [f for e in base["elements"] for f in e["faces"].values() if "forge_data" in f]
    if len(lit) != 4 or any(f["forge_data"].get("ambient_occlusion") is not False for f in lit):
        problems.append("models/block/l1_energy_cell/cell_base.json: four flat-shaded lit faces"
                        " need forge_data.ambient_occlusion=false")
    if base.get("render_type") != "cutout_mipped":
        problems.append("models/block/l1_energy_cell/cell_base.json: this line uses cutout_mipped")
    for loc in ("en_us", "zh_cn"):
        if f"block.{NS}.l1_energy_cell" not in LANG_KEYS[loc]:
            problems.append(f"L1 energy cell: {loc} missing block name")
    print("L1 energy cell: 100,000 AE standalone / 200,000 AE subsystem, 8 recipes and 5 fullness models"
          " checked")


def check_ecop_crafting_units():
    """The ECOP plain crafting unit and 4M crafting storage, ported from the 1.21.1 line."""
    java = os.path.join(os.path.dirname(RES), "java", "cn", "dancingsnow", NS)
    for rel in ("block/crafting/CraftingUnitType.java",
                "block/crafting/CraftingStorage4MType.java",
                "block/crafting/CraftingUnitBlock.java",
                "block/crafting/CraftingStorage4MBlock.java",
                "client/renderer/blockentity/CraftingStorage4MModelProvider.java",
                "mixin/CraftingUnit4MInstallMixin.java"):
        if not os.path.isfile(os.path.join(java, rel)):
            problems.append(f"ecop crafting units: missing java/{rel}")
    storage_type = open(os.path.join(java, "block/crafting/CraftingStorage4MType.java"),
                        encoding="utf-8").read()
    unit_type = open(os.path.join(java, "block/crafting/CraftingUnitType.java"),
                     encoding="utf-8").read()
    if "BYTES_4M = 1L << 22" not in storage_type or "return 16;" not in storage_type:
        problems.append("CraftingStorage4MType: expected 4M bytes and 16 co-processor threads")
    if "return 0;" not in unit_type or "return 16;" not in unit_type:
        problems.append("CraftingUnitType: expected 0 bytes and 16 co-processor threads")
    mixins = os.path.join(os.path.dirname(os.path.dirname(ASSET_DIR)),
                          "neoecoprototype1201.mixins.json")
    if "CraftingUnit4MInstallMixin" not in open(mixins, encoding="utf-8").read():
        problems.append("neoecoprototype1201.mixins.json: missing CraftingUnit4MInstallMixin")
    reg = open(os.path.join(java, "registration/ModRegistration.java"), encoding="utf-8").read()
    bes = open(os.path.join(java, "registration/ModBlockEntities.java"), encoding="utf-8").read()
    client = open(os.path.join(java, "Prototype1201Client.java"), encoding="utf-8").read()
    for name in ("simplify_crafting_unit", "simplify_crafting_storage_4m"):
        if f'BLOCKS.register("{name}"' not in reg or f'BLOCK_ITEMS.register("{name}"' not in reg:
            problems.append(f"ModRegistration: {name} block and item must both be registered")
        if f'registerType("{name}", CraftingBlockEntity.class' not in bes:
            problems.append(f"ModBlockEntities: missing AE2 crafting block entity type for {name}")
    for form in ("simplify_crafting_unit_block_formed", "simplify_crafting_storage_4m_formed"):
        if f'"block/crafting/{form}"' not in client or "BuiltInModelHooks.addBuiltInModel" not in client:
            problems.append(f"Prototype1201Client: formed built-in model {form} not registered")
    for block in ("CRAFTING_UNIT_BLOCK", "CRAFTING_STORAGE_4M_BLOCK"):
        if (f"ModRegistration.{block}.get(), net.minecraft.client.renderer.RenderType.cutout()"
                not in client):
            problems.append(f"Prototype1201Client: {block} needs RenderType.cutout() so the"
                            " transparent light sprite does not render as a black base")
    for name in ("simplify_crafting_unit", "simplify_crafting_storage_4m"):
        recipe = json.load(open(os.path.join(RECIPE_DIR, name + ".json"), encoding="utf-8"))
        if recipe.get("result") != {"item": NS + ":" + name, "count": 1}:
            problems.append(f"recipes/{name}.json: expected 1.20.1 result.item = {NS}:{name}")
        loot = json.load(open(os.path.join(DATA_DIR, "loot_tables", "blocks",
                                           name + ".json"), encoding="utf-8"))
        entries = loot["pools"][0]["entries"]
        if entries[0].get("name") != NS + ":" + name:
            problems.append(f"loot_tables/blocks/{name}.json: wrong drop")
        for loc in ("en_us", "zh_cn"):
            if f"block.{NS}.{name}" not in LANG_KEYS[loc]:
                problems.append(f"ecop crafting units: {loc} missing block.{NS}.{name}")
        bs = json.load(open(os.path.join(ASSET_DIR, "blockstates", name + ".json"), encoding="utf-8"))
        variants = bs.get("variants", {})
        if set(variants) != {"formed=false", "formed=true"}:
            problems.append(f"blockstates/{name}.json: expected formed=false/formed=true")
    upgrade = json.load(open(os.path.join(RECIPE_DIR, "simplify_crafting_storage_4m.json"),
                             encoding="utf-8"))
    expected_ingredients = [{k: NS + ":" + v} for k, v in
                            (("item", "simplify_crafting_unit"),
                             ("item", "simplify_storage_component_4m"))]
    if upgrade.get("type") != "minecraft:crafting_shapeless" or sorted(
            upgrade.get("ingredients", []), key=lambda d: d["item"]) != sorted(
            expected_ingredients, key=lambda d: d["item"]):
        problems.append("recipes/simplify_crafting_storage_4m.json: expected shapeless unit + 4M component")
    textures = ["simplify_crafting_storage_4m.png", "simplify_crafting_storage_4m.png.mcmeta",
                "simplify_crafting_unit_block.png"]
    textures += ["simplify_crafting_storage_4m_" + suffix + ".png"
                 for suffix in ("ring_corner", "ring_side_hor", "ring_side_ver", "base", "light")]
    textures += ["simplify_crafting_storage_4m_light.png.mcmeta", "simplify_crafting_unit_base.png"]
    for name in textures:
        if not os.path.isfile(os.path.join(ASSET_DIR, "textures", "block", "crafting", name)):
            problems.append(f"ecop crafting units: missing texture block/crafting/{name}")
    for tag in ("mineable/pickaxe", "needs_stone_tool"):
        text = open(os.path.join(os.path.dirname(DATA_DIR), "minecraft", "tags", "blocks",
                                 tag + ".json"), encoding="utf-8").read()
        for name in ("simplify_crafting_unit", "simplify_crafting_storage_4m"):
            if f'"{NS}:{name}"' not in text:
                problems.append(f"tags/blocks/{tag}.json: missing {NS}:{name}")
    for loc in ("neoecoprototype1201_intro", "_zh_cn/neoecoprototype1201_intro"):
        page = open(os.path.join(ASSET_DIR, "ae2guide", loc, "computation_system.md"),
                    encoding="utf-8").read()
        for name in ("simplify_crafting_unit", "simplify_crafting_storage_4m"):
            if f'  - {NS}:{name}\n' not in page:
                problems.append(f"guide/{loc}/computation_system.md: missing item_ids {NS}:{name}")
    print("ecop crafting units: plain unit + 4M storage, 16 threads each, mixin, built-in models,"
          " 10 textures and both guides checked")


def check_small_parity():
    """Small 1.21.1 parity items: two hidden advancements, c: tag aliases and two final art fixes."""
    import hashlib
    for name, parent, icon, trigger in (
            ("ec9_assembler", "assembler_built", "ec9_processor_assembler", "minecraft:inventory_changed"),
            ("eco_delight", "root", "cryotheum_ice_cream", "minecraft:consume_item")):
        path = os.path.join(ADV_DIR, name + ".json")
        if not os.path.isfile(path):
            problems.append(f"advancements/{name}.json: missing hidden advancement")
            continue
        data = json.load(open(path, encoding="utf-8"))
        if data.get("parent") != NS + ":" + parent:
            problems.append(f"advancements/{name}.json: expected parent {NS}:{parent}")
        if data.get("display", {}).get("icon") != {"item": NS + ":" + icon}:
            problems.append(f"advancements/{name}.json: expected 1.20.1 icon.item = {NS}:{icon}")
        if any(c.get("trigger") != trigger for c in data.get("criteria", {}).values()):
            problems.append(f"advancements/{name}.json: expected trigger {trigger}")
        for loc in ("en_us", "zh_cn"):
            for suffix in ("title", "description"):
                if f"advancement.{NS}.{name}.{suffix}" not in LANG_KEYS[loc]:
                    problems.append(f"lang/{loc}: missing advancement.{NS}.{name}.{suffix}")

    c_root = os.path.join(RES, "data", "c", "tags")
    aliases = ("blocks/ores/cryotheum", "blocks/ores", "blocks/budding_blocks",
               "blocks/buds", "blocks/clusters", "items/ores/cryotheum", "items/ores",
               "items/gems/grette", "items/dusts/grette", "items/gems", "items/dusts",
               "items/budding_blocks", "items/buds", "items/clusters")
    for rel in aliases:
        path = os.path.join(c_root, rel.replace("/", os.sep) + ".json")
        if not os.path.isfile(path):
            problems.append(f"data/c/tags/{rel}.json: missing 1.21.1 c: tag alias")
            continue
        data = json.load(open(path, encoding="utf-8"))
        if data.get("replace"):
            problems.append(f"data/c/tags/{rel}.json: replace=true clobbers other mods' c: entries")
        for entry in data.get("values", []):
            member = entry["id"] if isinstance(entry, dict) else entry
            if member.startswith("#c:"):
                # Tag ids omit the items/blocks/ layer that FileDataElement puts in the path.
                kind = rel.split("/", 1)[0]
                target = os.path.join(c_root, kind,
                                      member[1:].split(":", 1)[1].replace("/", os.sep) + ".json")
                if not os.path.isfile(target):
                    problems.append(f"data/c/tags/{rel}.json: tag reference {member} is not shipped")
            elif member.startswith(NS + ":"):
                if member not in OURS:
                    problems.append(f"data/c/tags/{rel}.json: {member} is not registered on this line")
            else:
                problems.append(f"data/c/tags/{rel}.json: {member} needs a namespace")

    # Byte-for-byte final art from 1.21.1: end_cryotheum_ore (378653a0f) and
    # grette_crystal (fcdc22a02, the left-edge stray pixel cleanup).
    for rel, digest in (("textures/block/end_cryotheum_ore.png",
                         "c4585fcbcb42031744390ece6e8a2ae20dacfdee0aa09b3b6888f08b3d007b51"),
                        ("textures/item/grette_crystal.png",
                         "585558141151e25e5dcebbab49478dfddc55847b57e0eb816a81f2813617d179")):
        path = os.path.join(ASSET_DIR, rel)
        if (not os.path.isfile(path)
                or hashlib.sha256(open(path, "rb").read()).hexdigest() != digest):
            problems.append(f"assets/{rel}: art is not the 1.21.1 final version")
    print(f"small parity: 2 hidden advancements, {len(aliases)} c: tag aliases and 2 final art"
          " files checked")


def check_recipe_parity():
    """1.21.1's late recipe adjustments: small-bulk, worker/EC9, mother-rock dust and grette compat."""
    def recipe(name):
        return json.load(open(os.path.join(RECIPE_DIR, name + ".json"), encoding="utf-8"))

    for name, housing in (("simplify_small_bulk_storage_cell", "megacells:mega_item_cell_housing"),
                          ("simplify_small_bulk_fluid_storage_cell", "megacells:mega_fluid_cell_housing")):
        r = recipe(name)
        body = r["recipes"][0]["recipe"]
        if (body.get("type") != "minecraft:crafting_shapeless"
                or body.get("ingredients", []).count({"item": "megacells:cell_component_1m"}) != 2):
            problems.append(f"recipes/{name}.json: expected shapeless with two 1M components")
    for name, housing in (("simplify_small_bulk_storage_matrix_housing",
                           "megacells:mega_item_cell_housing"),
                          ("simplify_small_bulk_fluid_storage_matrix_housing",
                           "megacells:mega_fluid_cell_housing")):
        body = recipe(name)["recipes"][0]["recipe"]
        if (body.get("type") != "minecraft:crafting_shapeless"
                or set(json.dumps(x, sort_keys=True) for x in body.get("ingredients", [])) != {
                    json.dumps({"item": housing}, sort_keys=True),
                    json.dumps({"item": NS + ":simplify_green_crystal_matrix"}, sort_keys=True)}):
            problems.append(f"recipes/{name}.json: expected shapeless housing + green crystal matrix")
    worker = recipe("simplify_crafting_worker")
    if (worker.get("pattern") != ["ABA", "DCD", "ACA"]
            or worker.get("key", {}).get("A") != {"item": "ae2:16k_crafting_storage"}):
        problems.append("recipes/simplify_crafting_worker.json: expected 1.21.1 ABA/DCD/ACA recipe")
    ec9 = recipe("ec9_processor_assembler")
    if (ec9.get("pattern") != ["BCB", "CAC", "DCD"]
            or ec9.get("key", {}).get("A") != {"item": "neoecoae:crafting_worker"}):
        problems.append("recipes/ec9_processor_assembler.json: expected 1.21.1 BCB/CAC/DCD recipe")
    dust = recipe("inscriber/grette_mother_rock_dust")
    if (dust.get("type") != "ae2:inscriber"
            or dust.get("ingredients", {}).get("middle") != {"tag": "forge:budding_blocks"}):
        problems.append("recipes/inscriber/grette_mother_rock_dust.json: expected budding_blocks"
                        " inscriber easter egg")
    compat = {
        "crushing/grette_crystal_dust": ("mekanism", "mekanism:crushing"),
        "pulverizer/grette_crystal_dust": ("ae2cs", "ae2cs:crystal_pulverizer_recipe_serializer"),
        "crystal_catalyzer/flawless_budding_grette": ("ae2lt", "ae2lt:crystal_catalyzer"),
        "crystal_catalyzer/grette_crystal_block": ("ae2lt", "ae2lt:crystal_catalyzer"),
        "crystal_catalyzer/grette_crystal_block_dust": ("ae2lt", "ae2lt:crystal_catalyzer"),
        "resonating_aggregator_factory/flawless_budding_grette": (
            "ae2cs", "ae2cs:resonating_aggregator_factory_recipe_serializer"),
    }
    for name, (mod, rtype) in compat.items():
        data = recipe(name)
        if data.get("type") != "forge:conditional":
            problems.append(f"recipes/{name}.json: must be forge:conditional gated on {mod}")
            continue
        entry = data["recipes"][0]
        if (entry["conditions"] != [{"type": "forge:mod_loaded", "modid": mod}]
                or entry["recipe"].get("type") != rtype):
            problems.append(f"recipes/{name}.json: expected {mod} gate and {rtype} serializer")
    # AAE 1.20.1 uses a CompoundTag output codec ("#c": "ae2:i") plus IngredientStack codecs for
    # fluid/input_items; copying 1.21.1's input_fluid/output crashes RecipeManager with an NPE.
    for name, fluid in (("reaction_chamber/grette_crystal_from_cryotheum", "neoecoae:cryotheum_solution"),
                        ("reaction_chamber/grette_crystal_from_ice_cream", NS + ":cryotheum_ice_cream")):
        data = recipe(name)
        entry = data.get("recipes", [{}])[0]
        body = entry.get("recipe", {})
        if (data.get("type") != "forge:conditional"
                or entry.get("conditions") != [{"type": "forge:mod_loaded", "modid": "advanced_ae"}]
                or body.get("type") != "advanced_ae:reaction"
                or body.get("energy") != 500000
                or body.get("fluid") != {"fluidStack": {"Amount": 500, "FluidName": fluid}}
                or body.get("output") != {"#": 64, "#c": "ae2:i", "id": NS + ":grette_crystal"}
                or body.get("input_items") != [
                    {"amount": 32, "ingredient": {"item": "neoecoae:energized_fluix_crystal"}},
                    {"amount": 32, "ingredient": {"tag": "c:dusts/grette"}}]):
            problems.append(f"recipes/{name}.json: expected 1.20.1 AAE reaction shape")
    for folder, _, files in os.walk(RECIPE_DIR):
        for name in sorted(f for f in files if f.endswith(".json")):
            data = json.load(open(os.path.join(folder, name), encoding="utf-8"))
            body = data["recipes"][0]["recipe"] if data.get("type") == "forge:conditional" else data
            if "input_fluid" in body or (body.get("type") == "advanced_ae:reaction"
                                         and "#c" not in body.get("output", {})):
                problems.append(f"{name}: 1.21.1 AAE reaction shape crashes RecipeManager on 1.20.1")
    assembler_extras = {
        "processor_assembler_kouooki_doll": {"item": NS + ":fumo_doll_kouooki", "count": 1},
        "processor_assembler_reliqwq_doll": {"item": NS + ":fumo_doll_reliqwq", "count": 1},
        "processor_assembler_yang120_doll": {"item": NS + ":fumo_doll_yang120", "count": 1},
        "processor_assembler_snowballs_to_powder_snow": None,
    }
    for name, result in assembler_extras.items():
        if recipe(name).get("type") != NS + ":processor_assembler" or recipe(name).get("result") != result:
            problems.append(f"recipes/{name}.json: expected processor_assembler recipe")
    if recipe("processor_assembler_snowballs_to_powder_snow").get("fluid_result") != {
            "id": NS + ":powder_snow", "amount": 1000}:
        problems.append("recipes/processor_assembler_snowballs_to_powder_snow.json: expected 1000 mB powder snow")
    overload = recipe("processor_assembler_overload_processor")
    if (overload.get("type") != "forge:conditional"
            or overload["recipes"][0]["conditions"] != [{"type": "forge:mod_loaded", "modid": "ae2lt"}]
            or overload["recipes"][0]["recipe"].get("result") != {"item": "ae2lt:overload_processor", "count": 1}):
        problems.append("recipes/processor_assembler_overload_processor.json: expected ae2lt-gated recipe")
    transform = recipe("transform/grette_crystal_from_dust")
    if (transform.get("type") != "ae2:transform"
            or transform.get("circumstance") != {"type": "fluid", "tag": "minecraft:water"}
            or transform.get("result") != {"count": 2, "item": NS + ":grette_crystal"}):
        problems.append("recipes/transform/grette_crystal_from_dust.json: expected AE2 water transform"
                        " yielding two crystals")
    # 1.21.1's remaining registered-output recipes, plus the two source-cell disassembly mirrors.
    for card, cable in (("ae2_cable_interface_to_l1_powered_card", "cable_powered_me_interface"),
                        ("ae2_cable_interface_to_l1_superconductive_card",
                         "cable_superconductive_interface")):
        data = recipe(card)
        if (data.get("type") != "minecraft:crafting_shapeless"
                or data.get("ingredients") != [{"item": NS + ":" + cable}, {"tag": "c:ingots"}]
                or data.get("result") != {"item": NS + ":" + card.replace("cable_", ""),
                                          "count": 1}):
            problems.append(f"recipes/{card}.json: expected {cable} + c:ingots -> L1 card")
    if (recipe("grette_crystal_block").get("pattern") != ["AA", "AA"]
            or recipe("grette_crystal_block").get("result") != {
                "item": NS + ":grette_crystal_block", "count": 1}
            or recipe("grette_crystal_from_block").get("ingredients") != [
                {"item": NS + ":grette_crystal_block"}]
            or recipe("grette_crystal_from_block").get("result") != {
                "item": NS + ":grette_crystal", "count": 4}):
        problems.append("grette crystal block: expected 4 crystals <-> 1 block")
    for tier in ("1m", "4m"):
        dis = os.path.join(DISASSEMBLY_DIR, f"simplify_source_storage_cell_{tier}.json")
        body = json.load(open(dis, encoding="utf-8"))["recipes"][0]["recipe"]
        if {"count": 1, "item": NS + f":simplify_storage_component_{tier}"} not in body.get(
                "cell_disassembly_items", []):
            problems.append(f"recipes/disassembly/simplify_source_storage_cell_{tier}.json:"
                            " must return simplify_storage_component_" + tier)
    # 12 pure-data recipe alignments with 1.21.1 that have no 1.20.1 API or balance exception.
    if (recipe("pigmee_storage_cell").get("ingredients", [{}])[1].get("item") != "ae2:cell_component_1k"
            or json.load(open(os.path.join(DISASSEMBLY_DIR, "pigmee_storage_cell.json"),
                              encoding="utf-8"))["cell_disassembly_items"][1]["item"]
            != "ae2:cell_component_1k"
            or recipe("pigmee_storage_matrix_housing").get("pattern", [])[1] != "BDB"
            or recipe("pigmee_storage_matrix_housing").get("key", {}).get("D")
            != {"item": "minecraft:cooked_porkchop"}
            or recipe("processor_assembler_snowball").get("result", {}).get("count") != 16
            or recipe("simplify_crafting_pattern_bus").get("key", {}).get("C")
            != {"item": NS + ":simplify_pattern_provider"}
            or "neoecoae:eco_cell_component_16m" not in json.dumps(recipe("simplify_singularity_cell"))
            or "ae2:annihilation_plane" not in json.dumps(recipe("simplify_sky_stone_dust_cell"))
            or "neoecoae:eco_cell_component_64m" in json.dumps(recipe("simplify_sky_stone_dust_cell"))):
        problems.append("recipe parity: pigmee / snowball / pattern bus / growing cells drifted from 1.21.1")
    iws = {"energized_computation_core": (66600, NS + ":superconductive_interface"),
           "fumo_doll_yang120_cpu": (16000, NS + ":simplify_crafting_storage_4m")}
    for name, (energy, marker) in iws.items():
        data = recipe(name)
        if data.get("type") != "neoecoae:integrated_working_station" or data.get("energy") != energy \
                or marker not in json.dumps(data.get("inputItems", [])):
            problems.append(f"recipes/{name}.json: expected 1.21.1 IWS recipe")
    for tier, marker in (("1_4", NS + ":energized_computation_cell_4m"),
                         ("4_6", "neoecoae:eco_computation_cell_l6"),
                         ("6_9", "neoecoae:eco_computation_cell_l9")):
        data = recipe("integrated_working_station/migration_drive_" + tier)
        if marker not in json.dumps(data.get("inputItems", [])):
            problems.append(f"recipes/integrated_working_station/migration_drive_{tier}.json:"
                            " missing 1.21.1 computation cell input")
    # Growth-family art was still on the old teal palette while the building family had been synced.
    art = {
        "textures/block/chipped_budding_grette.png":
            "0685571ea2ae7ba74097b1d462823874fcacfbb123774ba126f771df4ffbbf4d",
        "textures/block/flawed_budding_grette.png":
            "be63846d9f65ef7a68766a4db6a702866ec90fa144bfa324867401fcb8701110",
        "textures/block/flawless_budding_grette.png":
            "90126c268325224499a1aac3946a955f7ceeeaa62b8581ff7c45c4665b4d80cf",
        "textures/block/damaged_budding_grette.png":
            "85681799ceba24469e2b62f8cdd3f471c1910240cdfc5a31588832bfa0657ca5",
        "textures/block/small_grette_bud.png":
            "d39d56755da355e18679d51d91487e3dca9565993b308ded7b28da7d5c76ce56",
        "textures/block/medium_grette_bud.png":
            "446a61baf79c7900900f4d7692e5e9e24a2d0e75f4e669ade7c7d8f015f97bf7",
        "textures/block/large_grette_bud.png":
            "17000c114f8cf9e2427e66ba79322f515f6b6d6bc105210818694bdbea4955a9",
        "textures/item/grette_crystal_dust.png":
            "ba79a00c11eee96b8d71f36bee24a698b9595fda681769edf29534cbe934bfeb",
        "textures/block/grette_cluster.png":
            "03d613919ab532ac0da6a3cef734e4b5fe52a43b2733bb4a7d145f52304169b2",
    }
    for rel, digest in art.items():
        path = os.path.join(ASSET_DIR, rel)
        if (not os.path.isfile(path)
                or hashlib.sha256(open(path, "rb").read()).hexdigest() != digest):
            problems.append(f"assets/{rel}: growth-family art is not the 1.21.1 final palette")
    print(f"recipe parity: 7 adjusted recipes, {len(compat) + 4} grette compat recipes,"
          " 5 assembler extras, 4 synced extras, 12 aligned recipes, 2 source disassembly mirrors and"
          f" {len(art)} growth-family art files checked")


def check_assembler_hand_feed():
    """The assembler's nine grid slots are a real hand-feed inventory, not a display-only preview."""
    def java(rel):
        return java_without_comments(open(os.path.join(JAVA_DIR, *rel.split("/")), encoding="utf-8").read())

    menu = java("menu/ProcessorAssemblerMenu.java")
    if ("DisplayOnlyGridSlot" in menu
            or "new appeng.menu.slot.AppEngSlot(inventory, slot)" not in menu):
        problems.append("ProcessorAssemblerMenu: grid slots must be writable AppEngSlot")
    if os.path.isfile(os.path.join(JAVA_DIR, "menu", "DisplayOnlyGridSlot.java")):
        problems.append("DisplayOnlyGridSlot.java: removed with the hand-fed grid, should not be shipped")

    recipes = java("recipe/ProcessorAssemblerRecipes.java")
    if "resolveByInputs(" not in recipes or "matchesUnits(units)" not in recipes:
        problems.append("ProcessorAssemblerRecipes: missing input-side lookup resolveByInputs")

    be = java("blockentity/crafting/SimplifyStonecuttingAssemblerBlockEntity.java")
    for needle in ("private void tryStartManualJob()",
                   "onChangeInventory(InternalInventory inv, int slot)",
                   "public int getCraftingProgress()",
                   "manualRecipe != null",
                   "getCurrentPattern() != null",
                   "grid.getTickManager().wakeDevice(node)",
                   "new TickingRequest(1, 1, false, false)",
                   "private long insertIntoNetwork(ItemStack stack)",
                   "private void ejectManualOutputToNetwork()"):
        if needle not in be:
            problems.append(f"SimplifyStonecuttingAssemblerBlockEntity: lost {needle}")
    tick_manual = be.split("private TickRateModulation tickManual(")[1].split("public void addAdditionalDrops")[0]
    if ("insertIntoNetwork(batch)" not in tick_manual
            or tick_manual.find("insertIntoNetwork(batch)") > tick_manual.find("wrapExternal(")):
        problems.append("tickManual: hand-fed output must enter the AE2 network before trying neighbours")
    if "manualRuns" not in be or "L1_MAX_RUNS_PER_CYCLE = 4" not in be:
        problems.append("SimplifyStonecuttingAssemblerBlockEntity: missing 1.21.1 manual batch sizing")
    if "new TickingRequest(1, 1, false)" in be:
        problems.append("SimplifyStonecuttingAssemblerBlockEntity: 1.20.1 TickingRequest needs 4 arguments")
    load_tag = be.split("public void loadTag(CompoundTag tag)")[1].split("@Override")[0]
    if "tryStartManualJob();" not in load_tag:
        problems.append("SimplifyStonecuttingAssemblerBlockEntity.loadTag: must restart hand-feed from the saved grid")
    print("assembler hand-feed: writable 9-slot grid, input-side lookup, manual cycle and wake checked")


MODEL_DIR = os.path.join(ASSET_DIR, "models")
TEXTURE_DIR = os.path.join(ASSET_DIR, "textures")
BLOCKSTATE_DIR = os.path.join(ASSET_DIR, "blockstates")
# The two folders whose models are named by a string literal in java rather than by a file the game
# discovers on its own: nothing bakes or draws a model the client code never names, and nothing draws a
# name whose file this line does not ship. Both directions are silent - the missing file is a purple
# block, the missing name is a model that never appears no matter how many faces it has.
NAMED_FOLDERS = {
    "block/computation_cable": ("ComputationCableModels.java", r'\bid\(\s*"([a-z0-9_]+)"'),
    "block/computation_cell": ("Prototype1201Client.java", r'computationModel\(\s*"([a-z0-9_]+)"'),
    # A part model nobody names is a part that draws nothing at all, and the other direction is a path
    # handed to PartModels that never bakes. Same silent pair as the two folders above. The lookbehind skips
    # AE2's own status overlays, which are its models to ship, not ours.
    # The interface cable faces name their base models from their own part classes, so this folder's
    # check reads three sources and unions them.
    "part": (["SimplifyPatternProviderPart.java", "PoweredInterfacePart.java",
              "SuperconductiveInterfacePart.java"], r'(?<!"ae2", )"part/([a-z0-9_]+)"'),
}


def java_cell_names():
    """Drive-chip model names the client and MatrixMaterials point at, for the block/cell folder.

    Three name sources, because the client names chips in three shapes: string literals
    (the rung arrays and the three single-family constants), the rungs() template whose
    medium argument is expanded here - item / fluid / chemical, the same three calls
    everyCellModel() makes; a family added there without adding it to this list turns the
    new files red, which is the accounting this check exists for - and MatrixMaterials'
    kind table, whose drive paths name the custom and small-bulk chips nothing else names.
    """
    root = os.path.join(os.path.dirname(RES), "java", "cn", "dancingsnow", "neoecoprototype1201")
    client = open(os.path.join(root, "Prototype1201Client.java"), encoding="utf-8").read()
    # The rungs() template carries "storage_cell_l0_" as a bare stem; a name that ends in the
    # underscore is that stem, not a model, so it is dropped here.
    named = {n for n in re.findall(r'"(storage_cell_[a-z0-9_]+)"', client)
             if not n.endswith("_")}
    for medium in ("item", "fluid", "chemical"):
        named |= {"storage_cell_l0_" + medium + "_1k",
                  "storage_cell_l0_" + medium + "_16k",
                  "storage_cell_l0_" + medium + "_64k",
                  "storage_cell_l1_" + medium,
                  "storage_cell_l1r_" + medium}
    materials = open(os.path.join(root, "api", "MatrixMaterials.java"), encoding="utf-8").read()
    named |= set(re.findall(r'"block/cell/(storage_cell_[a-z0-9_]+)"', materials))
    return named


def java_names(sources, pattern):
    """Every string literal the named helpers are called with, across the files that call them.

    sources is one file name or a list of them; a multi-file folder unions every source's literals.
    """
    if isinstance(sources, str):
        sources = [sources]
    root = os.path.join(os.path.dirname(RES), "java")
    named = set()
    seen_any = False
    for here, _, files in os.walk(root):
        for name in files:
            if name not in sources:
                continue
            seen_any = True
            text = open(os.path.join(here, name), encoding="utf-8").read()
            named |= set(re.findall(pattern, text))
    if not seen_any:
        problems.append(f"models: none of {sources} found, so no model name in them can be checked")
    return named


def check_models():
    lit = 0
    ao = {"false": 0, "true": 0, "absent": 0}
    for here, _, files in os.walk(MODEL_DIR):
        for name in sorted(files):
            if not name.endswith(".json"):
                continue
            path = os.path.join(here, name)
            where = "models/" + os.path.relpath(path, MODEL_DIR).replace(os.sep, "/")
            data = json.load(open(path, encoding="utf-8"))
            for key, value in data.get("textures", {}).items():
                # Generated at atlas stitch by neoecoae:workstation_palette from our colormap entry,
                # not shipped as a png; check_three_families verifies the palette and colormap png.
                if value.startswith(NS + ":block/working_station/controller_formed/colored/"):
                    continue
                if value.startswith(NS + ":") and not os.path.isfile(
                        os.path.join(TEXTURE_DIR, value.split(":", 1)[1] + ".png")):
                    problems.append(f"{where}: texture key {key} points at no png: {value}")
            parent = data.get("parent", "")
            if parent.startswith(NS + ":") and not os.path.isfile(
                    os.path.join(MODEL_DIR, parent.split(":", 1)[1] + ".json")):
                problems.append(f"{where}: parent model missing: {parent}")
            for element in data.get("elements", []):
                faces = list(element.get("faces", {}).values())
                lit_faces = [f for f in faces if f.get("forge_data")]
                if not lit_faces:
                    continue
                lit += len(lit_faces)
                # eco 20.5.3 puts "shade": false on every element that carries lit faces, and this line's
                # pack did too except in the fourteen controller elements found on 2026-11-02. The key is
                # not cosmetic: a shaded face is multiplied by its own direction (0.6 for the sides, 0.5
                # for the bottom) however bright forge_data makes it, so a missing flag makes our glow
                # read as a different texture beside eco's own art in the same host - which is what the
                # flash crystal array looked like inside an L4+ frame.
                if lit_faces != faces:
                    problems.append(f"{where}: element {element.get('name')!r} mixes lit and unlit faces"
                                    " - an element-level shade flag cannot be right for both")
                elif element.get("shade") is not False:
                    problems.append(f"{where}: element {element.get('name')!r} has {len(lit_faces)} lit"
                                    ' faces but no "shade": false, so the light is dimmed by direction')
                for face in lit_faces:
                    value = face["forge_data"].get("ambient_occlusion")
                    ao["absent" if value is None else ("false" if value is False else "true")] += 1
    for folder, (source, pattern) in NAMED_FOLDERS.items():
        shipped = {name[:-5] for name in os.listdir(os.path.join(MODEL_DIR, folder))
                   if name.endswith(".json")}
        named = java_names(source, pattern)
        for extra in sorted(shipped - named):
            problems.append(f"models/{folder}/{extra}.json: no java names it, so nothing bakes or draws"
                            f" it ({source})")
        for missing in sorted(named - shipped):
            problems.append(f"{source} names {folder}/{missing} but this line does not ship that model")
    cell_shipped = {name[:-5] for name in os.listdir(os.path.join(MODEL_DIR, "block/cell"))
                    if name.endswith(".json")}
    cell_named = java_cell_names()
    for extra in sorted(cell_shipped - cell_named):
        problems.append(f"models/block/cell/{extra}.json: no java names it, so nothing bakes or draws it"
                        " (Prototype1201Client / MatrixMaterials)")
    for missing in sorted(cell_named - cell_shipped):
        problems.append(f"the client names block/cell/{missing} but this line does not ship that model")
    print(f"models: {lit} lit faces on flat-shaded elements, every texture and parent resolving, "
          f"{len(os.listdir(os.path.join(MODEL_DIR, 'block/computation_cable')))} cable models named by "
          f"java, {len(cell_shipped)} drive-chip models all named; ambient_occlusion census {dict(ao)} - eco 20.5.3 spells false on all 830 of its lit "
          "faces and no model anywhere sets a top-level ambientocclusion, so true and absent are the "
          "same thing here: the number is the open question, not a failure")


def check_jade_keys():
    """Every Jade provider this line registers needs its own config translation, in both languages.

    Jade 11.13.2 (Forge 1.20.1) asserts config.jade.plugin_<modid>.<uid path> as the provider registers,
    and it does that only on a physical client. A missing key is not a missing label: the AssertionError
    lands inside the model-load path, so the game dies on the loading screen with the provider's uid in the
    message. Nothing short of starting a client sees this - which is how the machine-mind provider crashed
    the 2026-11-02 launch after the headless server had already called that boot clean.
    """
    langs = {loc: json.load(open(os.path.join(LANG_DIR, loc + ".json"), encoding="utf-8"))
             for loc in ("zh_cn", "en_us")}
    uids = sorted(java_names("SimplifyCraftingHostProvider.java", r'\.id\(\s*"([a-z0-9_]+)"'))
    for uid in uids:
        label = "config.jade.plugin_" + NS + "." + uid
        for loc, lang in langs.items():
            if label not in lang:
                problems.append(f"lang/{loc}: {label} is missing - Jade asserts it as the provider registers,"
                                " and that AssertionError kills the client on the loading screen")
    print(f"jade: {len(uids)} provider uid(s), each needing a config key in both languages")


def check_slot_count():
    """The provider's slot count lives in three places at once: the java constant, both languages'
    advancement text, and the box face, which draws three rows of nine. A drift is invisible until someone
    counts slots in a GUI, so the number is read back out of the source and compared with the prose.
    """
    root = os.path.join(os.path.dirname(RES), "java")
    text = None
    for here, _, files in os.walk(root):
        if "SimplifyPatternProviderBlockEntity.java" in files:
            text = open(os.path.join(here, "SimplifyPatternProviderBlockEntity.java"), encoding="utf-8").read()
            break
    if text is None:
        problems.append("slots: SimplifyPatternProviderBlockEntity.java not found")
        return
    found = re.search(r"PATTERN_SLOTS\s*=\s*(\d+)", text)
    if not found:
        problems.append("slots: no PATTERN_SLOTS constant in the provider's block entity")
        return
    slots = found.group(1)
    if slots != "27":
        problems.append(f"slots: the java constant says {slots}, the art draws 3 rows of 9 (27)")
    for loc in ("zh_cn", "en_us"):
        lang = json.load(open(os.path.join(LANG_DIR, loc + ".json"), encoding="utf-8"))
        for key in [k for k in lang if k.startswith("advancement." + NS + ".pattern_provider.")]:
            if "slot" in lang[key].lower() or "槽" in lang[key]:
                if slots not in re.findall(r"\d+", lang[key]):
                    problems.append(f"lang/{loc}: {key} advertises a different slot count than the code "
                                    f"({lang[key]!r} vs {slots})")
    print(f"provider: PATTERN_SLOTS = {slots}, both languages' text agrees")


def check_data_ids():
    """Every item, tag and block id in our data files has to be written with its namespace.

    This bites because it was missed once: a doll recipe carried "item": "simplify_storage_controller",
    and every other rule here only looks at strings that already look like ours, so the file passed while
    the game read it as minecraft:simplify_storage_controller and dropped the recipe with one ERROR line
    ("Unknown item ...") in the server log. A namespaced id is the only shape vanilla accepts.
    """
    total = 0
    scanned = 0
    for folder, _, files in os.walk(DATA_DIR):
        for name in sorted(f for f in files if f.endswith(".json")):
            path = os.path.join(folder, name)
            label = path.replace(RES + "/", "").replace("\\", "/")
            data = json.load(open(path, encoding="utf-8"))
            scanned += len(id_strings(data))
            for key, value in naked_ids(data):
                total += 1
                problems.append(f"{label}: {key}={value!r} has no namespace - the game reads it as "
                                f"minecraft:{value} and drops the file")
    # The denominator is printed on purpose: "0 problems" from a rule that matched nothing at all is the
    # same number as a blind scanner, and only this line can tell the two apart.
    print(f"data ids: {scanned} id-shaped strings scanned, {total} of them without a namespace")


def id_strings(node, key=None):
    """Every id-shaped string in a data file, namespace or not - the denominator for the rule above."""
    if isinstance(node, dict):
        return [found for child_key, child in node.items() if child_key != "type"
                for found in id_strings(child, child_key)]
    if isinstance(node, list):
        return [found for entry in node for found in id_strings(entry, key)]
    if isinstance(node, str) and key in ID_KEYS:
        return [node]
    return []


def naked_ids(node, key=None):
    """(key, value) for every id-shaped string that is missing its namespace."""
    if isinstance(node, dict):
        out = []
        for child_key, child in node.items():
            if child_key == "type":
                continue  # a RecipeType id is a serializer name, and the ones we ship are ours anyway
            out += naked_ids(child, child_key)
        return out
    if isinstance(node, list):
        out = []
        for entry in node:
            out += naked_ids(entry, key)
        return out
    if isinstance(node, str) and key in ID_KEYS and ":" not in node:
        return [(key, node)]
    return []


HAND_MINED_BLOCKS = {NS + ":fumo_doll_kouooki", NS + ":fumo_doll_reliqwq", NS + ":fumo_doll_tedxenon",
                     NS + ":fumo_doll_yang120", NS + ":fumo_doll_yang120_cpu", NS + ":fumo_doll_yang120_giant",
                     NS + ":cryotheum_ice_cream_block"}
# LiquidBlocks are placed fluid states, not mineable ore or solid dessert. Their noLootTable properties
# and lack of BlockItems are checked by the bounded family gate below.
LIQUID_BLOCKS = {NS + ":cryotheum_ice_cream", NS + ":dissolution_solution"}
# Our blocks whose Properties come from an AE2 constructor: the tool flag is not ours to set, so they
# carry the pickaxe entry (a tool-type declaration) but never the stone rung (a demand the flag would
# have to back). 1.21.1's guard keeps the same shape with its own three; the energized batteries are
# on this list HERE because this line's AE2 15.4.10 EnergyCellBlock ctor builds glassProps() itself.
AE2_OWNED_PROPS_BLOCKS = {NS + ":energized_energy_cell_16g", NS + ":energized_energy_cell_512g",
                          NS + ":simplify_pattern_provider", NS + ":simplify_powered_me_interface",
                          NS + ":superconductive_interface"}


def check_block_tags():
    """The 1.21.1 guard everyPlacedBlockIsStonePickaxeGated, as a data check.

    Every blockstate-registered block is stone-pickaxe gated unless it is hand-mined (the plushies)
    or its properties are AE2's: needs_stone_tool is the block list minus both exemptions, and
    mineable/pickaxe is the stone rung plus the AE2-owned set - a stone entry without the pickaxe
    entry is not a pickaxe block at all, and a pickaxe entry for a hand-mined plushie would make the
    wool demand a tool. The requiresCorrectToolForDrops flag that makes the stone rung bite lives in
    metal()'s copy(Blocks.IRON_BLOCK); blocks built from AE2 constructors cannot carry it, which is
    exactly why they are exempted instead of tagged.
    """
    blocks = {NS + ":" + name[:-5] for name in os.listdir(BLOCKSTATE_DIR)
              if name.endswith(".json") and name[:-5] not in GRETTE_STAGED}
    # Vanilla tool tags live in the MINECRAFT namespace - extending #minecraft:needs_stone_tool means
    # a file under data/minecraft/, not under the mod's own namespace.
    mc_tags = os.path.join(RES, "data", "minecraft", "tags", "blocks")
    pick = set(json.load(open(os.path.join(mc_tags, "mineable", "pickaxe.json"),
                               encoding="utf-8")).get("values", []))
    stone = set(json.load(open(os.path.join(mc_tags, "needs_stone_tool.json"),
                               encoding="utf-8")).get("values", []))
    expected_stone = blocks - HAND_MINED_BLOCKS - AE2_OWNED_PROPS_BLOCKS - LIQUID_BLOCKS
    if expected_stone != stone:
        problems.append("tags/blocks/needs_stone_tool is not our gated block list: missing="
                        + str(sorted(expected_stone - stone)) + " extra=" + str(sorted(stone - expected_stone)))
    if not stone <= pick:
        problems.append("tags/blocks/needs_stone_tool entries missing from mineable/pickaxe: "
                        + str(sorted(stone - pick)) + " - eco keeps stone as a subset of pickaxe")
    expected_pick = stone | AE2_OWNED_PROPS_BLOCKS
    if expected_pick != pick:
        problems.append("tags/blocks/mineable/pickaxe should be the stone rung plus the AE2-owned set:"
                        " missing=" + str(sorted(expected_pick - pick)) + " extra=" + str(sorted(pick - expected_pick))
                        + " - a hand-mined plushie in the pickaxe tag would demand a tool for wool")


def check_blockstates():
    """Two silent failures a blockstate can hold: a model nothing bakes, and a face nothing selects.

    A blockstate is the only place that names most of this pack's models, and a wrong path there costs
    nothing at load - the cell simply draws nothing, which reads as a missing texture or a ghost machine.
    The second rule is the 2026-11-02 mind port: the crafting controller publishes has_mind and mind_tier,
    so every shaped row has to carry all four appearance rows (no face, then the three bands). A forgotten
    one is invisible in every log and in every panel - a minded host would just keep drawing the plain face.
    """
    total_rows = 0
    named = 0
    for here, _, files in os.walk(BLOCKSTATE_DIR):
        for name in sorted(files):
            if not name.endswith(".json"):
                continue
            path = os.path.join(here, name)
            label = "blockstates/" + os.path.relpath(path, BLOCKSTATE_DIR).replace(os.sep, "/")
            data = json.load(open(path, encoding="utf-8"))
            rows = data.get("variants") or data.get("multipart") or []
            # "variants" maps a state string to either one model object or a list of them, and "multipart"
            # is already a list. Iterating a dict yields its keys - strings - so every row of every
            # variants file used to be skipped in silence: 69 of 563 model paths were ever looked at.
            groups = rows.values() if isinstance(rows, dict) else [rows]
            for group in groups:
                for entry in (group if isinstance(group, list) else [group]):
                    total_rows += 1
                    applies = entry.get("apply", entry) if isinstance(entry, dict) else entry
                    for apply in (applies if isinstance(applies, list) else [applies]):
                        model = apply.get("model") if isinstance(apply, dict) else None
                        if not model or not model.startswith(NS + ":"):
                            continue
                        named += 1
                        if not os.path.isfile(os.path.join(MODEL_DIR, model.split(":", 1)[1] + ".json")):
                            problems.append(f"{label}: names {model} and this line ships no such model")

    crafted = os.path.join(BLOCKSTATE_DIR, "simplify_crafting_system.json")
    if not os.path.isfile(crafted):
        problems.append("blockstates/simplify_crafting_system.json is missing - the mind rule has nothing to read")
        print(f"blockstates: {total_rows} rows, {named} of them naming one of our models")
        return
    rows = json.load(open(crafted, encoding="utf-8"))["multipart"]
    faces = [e for e in rows if e["when"].get("has_mind") == "true"]
    shaped = {}
    for entry in rows:
        when = entry["when"]
        if when.get("formed") != "true":
            continue
        key = (when.get("facing"), when.get("mirrored"), when.get("communication_interface"))
        shaped.setdefault(key, []).append(when.get("mind_tier", "absent"))
    for key, tiers in sorted(shaped.items()):
        if sorted(tiers) != ["0", "1", "2", "absent"]:
            problems.append(f"blockstates/simplify_crafting_system.json: the {key} shape offers {sorted(tiers)}"
                            " - a formed host needs the no-face row plus mind_tier 0, 1 and 2")
    for entry in faces:
        if "face" not in entry["apply"]["model"]:
            problems.append(f"blockstates/simplify_crafting_system.json: has_mind=true with"
                            f" {entry['apply']['model']} names no face model")
    print(f"blockstates: {total_rows} rows, {named} naming one of our models; the formed crafting "
          f"controller offers {len(shaped)} shapes x {len(faces)} face rows")


def check_texture_frames():
    """Every multi-frame-shaped png carries a .mcmeta, because a sprite sheet without one renders
    as all its frames squeezed into one slot. The shape test is h > w with h a multiple of w - the
    drive's level/type strips are square and pass; three deliveries already lost their mcmeta on
    the way over (singularity item, singularity drive housing, quantum omni layer) and each bug
    was a player-visible squeezed carousel. 1.21.1 is the mcmeta authority: a png this flag names
    gets its sidecar copied from there, byte for byte.
    """
    count = 0
    for here, _, files in os.walk(TEXTURE_DIR):
        for name in sorted(files):
            if not name.endswith(".png"):
                continue
            path = os.path.join(here, name)
            try:
                from PIL import Image
                width, height = Image.open(path).size
            except Exception:
                continue
            if height <= width or height % width or height // width < 2:
                continue
            count += 1
            if not os.path.isfile(path + ".mcmeta"):
                where = "textures/" + os.path.relpath(path, TEXTURE_DIR).replace(os.sep, "/")
                problems.append(f"{where}: {height // width} frames in a {width}-wide sheet with no"
                                " .mcmeta - the game renders every frame squeezed into one slot")
    print(f"textures: {count} multi-frame pngs, every one with a sidecar mcmeta" if not problems
          else f"textures: {count} multi-frame pngs")


def check_grette():
    """Check this bounded family against actual registrations, not just translated names.

    The general guide gate uses lang as its inventory. Also check the Java declarations here so a
    copied translation cannot hide a missing block/item. Loot predicates need a separate format check:
    1.21 component predicates are ignored by 1.20.1 and would make Silk Touch drops unconditional.
    """
    # Six AE2-style building families (main block + slab / stairs / wall), with grette_crystal_block
    # already part of the earlier growth-family block list.
    building = {"grette_crystal_slab", "grette_crystal_stairs", "grette_crystal_wall",
                "grette_cut_crystal_block", "grette_cut_crystal_slab", "grette_cut_crystal_stairs",
                "grette_cut_crystal_wall", "grette_pillar", "grette_pillar_slab",
                "grette_pillar_stairs", "grette_pillar_wall", "grette_crystal_bricks",
                "grette_crystal_brick_slab", "grette_crystal_brick_stairs", "grette_crystal_brick_wall",
                "grette_chiseled_crystal_block", "grette_chiseled_crystal_slab",
                "grette_chiseled_crystal_stairs", "grette_chiseled_crystal_wall",
                "grette_smooth_crystal_block", "grette_smooth_crystal_slab",
                "grette_smooth_crystal_stairs", "grette_smooth_crystal_wall"}
    blocks = {"small_grette_bud", "medium_grette_bud", "large_grette_bud", "grette_cluster",
              "grette_crystal_block", "flawless_budding_grette", "flawed_budding_grette",
              "chipped_budding_grette", "damaged_budding_grette"} | building
    active_building = {"grette_crystal_slab", "grette_crystal_stairs", "grette_crystal_wall"}
    materials = {"grette_crystal", "grette_crystal_dust"}
    java = os.path.join(os.path.dirname(RES), "java", "cn", "dancingsnow", NS)
    growth_path = os.path.join(java, "block", "grette", "GretteBuddingBlock.java")
    if not os.path.isfile(growth_path):
        problems.append("grette: growth class missing from the target package directory")
    wall_path = os.path.join(java, "block", "grette", "GretteWallBlock.java")
    if (not os.path.isfile(wall_path)
            or ".setValue(UP, false)" not in open(wall_path, encoding="utf-8").read()
            or ".setValue(WATERLOGGED, false)" not in open(wall_path, encoding="utf-8").read()):
        problems.append("grette: GretteWallBlock must default up=false and waterlogged=false")
    block_java = open(os.path.join(java, "registration", "ModRegistration.java"), encoding="utf-8").read()
    item_java = open(os.path.join(java, "Registration.java"), encoding="utf-8").read()
    if "public static final boolean GRETTE_FULL_BUILDING_FAMILY = false;" not in block_java:
        problems.append("grette: ModRegistration must pin GRETTE_FULL_BUILDING_FAMILY = false "
                        "(1.21.1 art-review staging of the five decorative variants)")
    for names, text, pattern in ((blocks - GRETTE_STAGED, block_java,
                                  r'registerBlock\(\s*"([a-z0-9_]+)"'),
                                 (materials, item_java, r'ITEMS\.register\(\s*"([a-z0-9_]+)"')):
        declared = re.findall(pattern, text)
        for name in sorted(names):
            if declared.count(name) != 1:
                problems.append(f"grette: {name} needs exactly one Java registration, got {declared.count(name)}")
    for name in sorted(GRETTE_STAGED):
        if "GRETTE_FULL_BUILDING_FAMILY ? registerBlock(\"" + name + "\"" not in block_java:
            problems.append(f"grette: staged {name} must stay behind GRETTE_FULL_BUILDING_FAMILY")
    for loc in ("en_us", "zh_cn"):
        for name in sorted(blocks | materials):
            key = ("block." if name in blocks else "item.") + NS + "." + name
            if key not in LANG_KEYS[loc]:
                problems.append(f"grette: {loc} is missing {key}")
    # Growth blocks carry one model and one texture each; the building family instead shares the
    # final main-block textures and composes slabs/stairs/walls from template models named by its
    # blockstates. The chiseled top/bottom textures were dropped when its caps became carved side art.
    shared_textures = {"grette_chiseled_crystal_block_side", "grette_chiseled_crystal_block_side_pulse",
                       "grette_crystal_block", "grette_crystal_bricks", "grette_cut_crystal_block",
                       "grette_pillar_bottom", "grette_pillar_side", "grette_pillar_top",
                       "grette_smooth_crystal_block"}
    for folder, names in (("blockstates", blocks),
                          ("models/block", blocks - building),
                          ("models/item", blocks | materials),
                          ("textures/block", (blocks - building) | shared_textures),
                          ("textures/item", materials)):
        for name in sorted(names):
            suffix = ".png" if folder.startswith("textures/") else ".json"
            path = os.path.join(ASSET_DIR, folder, name + suffix)
            if not os.path.isfile(path):
                problems.append(f"grette: missing {folder}/{name}{suffix}")
    for name in ("small_grette_bud", "medium_grette_bud", "large_grette_bud", "grette_cluster"):
        path = os.path.join(MODEL_DIR, "block", name + ".json")
        if os.path.isfile(path) and json.load(open(path, encoding="utf-8")).get("render_type") != "cutout_mipped":
            problems.append(f"grette: {name} model needs this line's cutout_mipped render type")
    for name in sorted(blocks):
        path = os.path.join(DATA_DIR, "loot_tables", "blocks", name + ".json")
        if not os.path.isfile(path):
            problems.append(f"grette: missing loot table for {name}")
            continue
        loot = json.load(open(path, encoding="utf-8"))
        if "random_sequence" in loot or any(key == "predicates" for key, _ in walk_strings(loot)):
            problems.append(f"grette: {name} loot still uses the 1.21 format")
        predicates = []

        def check_loot(node):
            if isinstance(node, dict):
                if node.get("condition") == "minecraft:match_tool":
                    predicates.append(node.get("predicate", {}).get("enchantments", []))
                if node.get("type") == "minecraft:item" and name not in GRETTE_STAGED:
                    check_id("grette loot " + name, node.get("name", ""))
                for child in node.values():
                    check_loot(child)
            elif isinstance(node, list):
                for child in node:
                    check_loot(child)

        check_loot(loot)
        expected = [] if name in building or name == "grette_crystal_block" else [[{
            "enchantment": "minecraft:silk_touch", "levels": {"min": 1}}]]
        if predicates != expected:
            problems.append(f"grette: {name} needs the 1.20.1 Silk Touch predicate, got {predicates}")
    for kind in ("blocks", "items"):
        groups = {"buds": {"small_grette_bud", "medium_grette_bud", "large_grette_bud"},
                  "clusters": {"grette_cluster"},
                  "budding_blocks": {name for name in blocks if "budding" in name}}
        if kind == "items":
            groups.update({"gems/grette": {"grette_crystal"}, "dusts/grette": {"grette_crystal_dust"},
                           "gems": {"#forge:gems/grette"}, "dusts": {"#forge:dusts/grette"}})
        for tag, names in sorted(groups.items()):
            path = os.path.join(RES, "data", "forge", "tags", kind, tag + ".json")
            if not os.path.isfile(path):
                problems.append(f"grette: missing Forge {kind} tag {tag}")
                continue
            values = json.load(open(path, encoding="utf-8")).get("values", [])
            expected = {name if name.startswith("#") else NS + ":" + name for name in names}
            if set(values) != expected:
                problems.append(f"grette: Forge {kind}/{tag} members {values}, expected {sorted(expected)}")
    recipe = os.path.join(RECIPE_DIR, "inscriber", "grette_crystal_dust.json")
    if not os.path.isfile(recipe):
        problems.append("grette: missing inscriber dust recipe")
    else:
        data = json.load(open(recipe, encoding="utf-8"))
        if (data.get("type") != "ae2:inscriber" or data.get("mode") != "inscribe"
                or data.get("ingredients") != {"middle": {"tag": "forge:gems/grette"}}
                or data.get("result") != {"item": NS + ":grette_crystal_dust", "count": 1}):
            problems.append("grette: dust recipe must inscribe forge:gems/grette into one dust (1.20.1 item key)")
    # Art-review staging keeps all 24 blocks' blockstates/models/loot tables/lang on disk for a
    # restore, but only the crystal-block family (4 blocks, 8 recipes) is registered and craftable.
    building_recipes = [name for name in os.listdir(RECIPE_DIR)
                        if name.startswith("grette_") and name.endswith(".json")]
    expected_recipes = {
        "grette_crystal_block.json", "grette_crystal_from_block.json",
        "grette_crystal_slab.json", "grette_crystal_slab_from_stonecutting.json",
        "grette_crystal_stairs.json", "grette_crystal_stairs_from_stonecutting.json",
        "grette_crystal_wall.json", "grette_crystal_wall_from_stonecutting.json",
    }
    if set(building_recipes) != expected_recipes:
        problems.append(f"grette: expected the 8 crystal-block recipes, found {len(building_recipes)}: "
                        f"missing={sorted(expected_recipes - set(building_recipes))}, "
                        f"extra={sorted(set(building_recipes) - expected_recipes)}")
    for name in building_recipes:
        data = json.load(open(os.path.join(RECIPE_DIR, name), encoding="utf-8"))
        if data.get("type") == "minecraft:stonecutting":
            # 1.20.1 SingleItemRecipe$Serializer reads result as a flat string and count at top level.
            if not isinstance(data.get("result"), str) or not isinstance(data.get("count", 1), int):
                problems.append(f"grette: recipes/{name} must use 1.20.1 stonecutting result string"
                                " and top-level count")
        elif "id" in data.get("result", {}) or "item" not in data.get("result", {}):
            problems.append(f"grette: recipes/{name} must use 1.20.1 result.item, not 1.21 result.id")
        for key, value in walk_strings(data):
            if key in ("tag", "item", "result") and isinstance(value, str) and value.startswith("neoecoprototype:"):
                problems.append(f"grette: recipes/{name} still uses the other line's namespace {value}")
    for name in sorted({"grette_crystal_block"} | building):
        path = os.path.join(BLOCKSTATE_DIR, name + ".json")
        for key, value in walk_strings(json.load(open(path, encoding="utf-8"))):
            if key == "model" and not value.startswith(NS + ":block/grette"):
                problems.append(f"grette: blockstates/{name}.json points at upstream model {value}")
    # 12-30 art finalisation (1.21.1 f27caaf10): vanilla shape tags make adjacent walls/stairs/slabs
    # connect, and stair/wall faces bind straight to the main block artwork like AE2. The earlier
    # phase-shifted _tiled textures cut the centred crystal frame in half on stair treads, so they
    # and the unused chiseled top/bottom textures were removed.
    mc_tags = os.path.join(RES, "data", "minecraft", "tags", "blocks")
    for tag, suffix in (("walls", "_wall"), ("stairs", "_stairs"), ("slabs", "_slab")):
        path = os.path.join(mc_tags, tag + ".json")
        expected = {NS + ":" + name for name in active_building if name.endswith(suffix)}
        if not os.path.isfile(path):
            problems.append(f"grette: missing minecraft:blocks/{tag}.json")
            continue
        values = set(json.load(open(path, encoding="utf-8")).get("values", []))
        if values != expected:
            problems.append(f"grette: minecraft:blocks/{tag}.json members {sorted(values)},"
                            f" expected {sorted(expected)}")
    final_textures = [
        "grette_crystal_block", "grette_cut_crystal_block", "grette_pillar_top",
        "grette_pillar_bottom", "grette_pillar_side", "grette_crystal_bricks",
        "grette_chiseled_crystal_block_side", "grette_chiseled_crystal_block_side_pulse",
        "grette_smooth_crystal_block",
    ]
    for name in final_textures:
        path = os.path.join(ASSET_DIR, "textures", "block", name + ".png")
        if not os.path.isfile(path):
            problems.append(f"grette: missing final art textures/block/{name}.png")
    leftover = [f for f in os.listdir(os.path.join(ASSET_DIR, "textures", "block"))
                if f.startswith("grette_") and ("_tiled" in f
                                                or f in ("grette_chiseled_crystal_block_top.png",
                                                         "grette_chiseled_crystal_block_bottom.png"))]
    if leftover:
        problems.append(f"grette: obsolete phase/unused textures still on disk: {sorted(leftover)}")
    pulse_mcmeta = os.path.join(ASSET_DIR, "textures", "block",
                                "grette_chiseled_crystal_block_side_pulse.png.mcmeta")
    if not os.path.isfile(pulse_mcmeta):
        problems.append("grette: missing animated pulse mcmeta")
    # Each stair/wall model must bind the same main-block artwork on every slot (AE2-style), except
    # pillar stairs whose caps use the pillar end face and chiseled stairs whose caps use the carved side.
    family_art = {
        "crystal": "grette_crystal_block",
        "cut_crystal": "grette_cut_crystal_block",
        "pillar": "grette_pillar_side",
        "crystal_brick": "grette_crystal_bricks",
        "chiseled_crystal": "grette_chiseled_crystal_block_side",
        "smooth_crystal": "grette_smooth_crystal_block",
    }
    def expected_bindings(fname):
        for stem, tex in sorted(family_art.items(), key=lambda kv: -len(kv[0])):
            if fname.startswith("grette_" + stem + "_"):
                if stem == "pillar" and "_stairs" in fname:
                    return ({"top": "grette_pillar_top", "bottom": "grette_pillar_top",
                             "side": "grette_pillar_side"}, None)
                return None, tex
        return None, None
    bound_models = 0
    for folder, names in (("block", [f for f in os.listdir(os.path.join(MODEL_DIR, "block"))
                                     if f.startswith("grette_")
                                     and f.endswith(".json")
                                     and any(f.endswith(s) for s in
                                             ("_stairs.json", "_stairs_inner.json", "_stairs_outer.json",
                                              "_wall_post.json", "_wall_side.json", "_wall_side_tall.json"))]),
                          ("item", [name + ".json" for name in sorted(building)
                                    if name.endswith(("_stairs", "_wall"))])):
        for fname in names:
            caps, tex = expected_bindings(fname)
            data = json.load(open(os.path.join(MODEL_DIR, folder, fname), encoding="utf-8"))
            refs = data.get("textures", {})
            if caps is not None:
                want = {k: NS + ":block/" + v for k, v in caps.items()}
            elif tex:
                want = {k: NS + ":block/" + tex for k in refs}
            else:
                want = {}
            if not refs or refs != want:
                problems.append(f"grette: models/{folder}/{fname} binds {refs}, expected {want}")
            else:
                bound_models += 1
    if bound_models != 48:
        problems.append(f"grette: expected 48 main-block-bound stair/wall models, found {bound_models}")
    # Chiseled caps and slabs carry the carved pattern (pulse on the full block, static on slabs).
    carved = {"grette_chiseled_crystal_block.json": ("end", "side")}
    for fname, slots in carved.items():
        refs = json.load(open(os.path.join(MODEL_DIR, "block", fname), encoding="utf-8")).get("textures", {})
        want = {k: NS + ":block/grette_chiseled_crystal_block_side_pulse" for k in slots}
        if refs != want:
            problems.append(f"grette: models/block/{fname} must bind the pulse carved side, got {refs}")
    for folder in ("block", "item"):
        for fname in sorted(f for f in os.listdir(os.path.join(MODEL_DIR, folder))
                            if f.startswith("grette_chiseled_crystal_slab") and f.endswith(".json")):
            refs = json.load(open(os.path.join(MODEL_DIR, folder, fname), encoding="utf-8")).get("textures", {})
            want = {k: NS + ":block/grette_chiseled_crystal_block_side" for k in refs}
            if not refs or refs != want:
                problems.append(f"grette: models/{folder}/{fname} must bind the static carved side, got {refs}")
    cluster = os.path.join(MODEL_DIR, "block", "grette_cluster.json")
    if json.load(open(cluster, encoding="utf-8")).get("render_type") != "cutout_mipped":
        problems.append("grette: grette_cluster.json must keep this line's cutout_mipped render type")
    print(f"grette: {len(blocks - GRETTE_STAGED)} active block/item pairs (4 building + 8 growth),"
          f" {len(GRETTE_STAGED)} staged variants kept on disk, {len(materials)} materials,"
          f" {len(building_recipes)} building recipes, {bound_models} AE2-bound stair/wall models,"
          f" vanilla shape tags, loot predicates and Forge tags checked")


def check_cold_content():
    """Validate the bounded registry spaces, old serializers, loot and fluid-only model roots."""
    ores = {"cryotheum_ore", "nether_cryotheum_ore", "end_cryotheum_ore"}
    expected = {
        "BLOCKS": ores | {"cryotheum_ice_cream", "cryotheum_ice_cream_block", "dissolution_solution"},
        "ITEMS": ores | {"cryotheum_ice_cream", "cryotheum_ice_cream_block",
                         "cryotheum_ice_cream_bucket", "dissolution_bucket"},
        "FLUIDS": {"cryotheum_ice_cream", "flowing_cryotheum_ice_cream",
                   "dissolution_solution", "flowing_dissolution_solution",
                   "powder_snow", "flowing_powder_snow"},
        "FLUID_TYPES": {"cryotheum_ice_cream", "dissolution_solution", "powder_snow"},
    }
    for kind, names in expected.items():
        actual = COLD_REGISTRATIONS[kind]
        if set(actual) != names or len(actual) != len(names):
            problems.append(f"cold: {kind} registrations {actual}, expected once each: {sorted(names)}")
    for loc in ("en_us", "zh_cn"):
        for kind, names in (("block", expected["BLOCKS"]),
                            ("item", expected["ITEMS"] - ores - {"cryotheum_ice_cream_block"}),
                            ("fluid", {"powder_snow"}),
                            ("fluid_type", expected["FLUID_TYPES"])):
            for name in names:
                if f"{kind}.{NS}.{name}" not in LANG_KEYS[loc]:
                    problems.append(f"cold: {loc} missing {kind}.{NS}.{name}")
    for name in expected["ITEMS"]:
        if not os.path.isfile(os.path.join(MODEL_DIR, "item", name + ".json")):
            problems.append(f"cold: item model missing for {name}")
    for name in expected["BLOCKS"]:
        if not os.path.isfile(os.path.join(BLOCKSTATE_DIR, name + ".json")):
            problems.append(f"cold: blockstate missing for {name}")
    for name in ores | {"cryotheum_ice_cream_block"}:
        path = os.path.join(DATA_DIR, "loot_tables", "blocks", name + ".json")
        if not os.path.isfile(path):
            problems.append(f"cold: loot table missing for {name}")
            continue
        data = json.load(open(path, encoding="utf-8"))
        if "random_sequence" in data:
            problems.append(f"cold: {name} still has a 1.21 random_sequence")
        if name in ores:
            children = data.get("pools", [{}])[0].get("entries", [{}])[0].get("children", [])
            predicate = {"enchantments": [{"enchantment": "minecraft:silk_touch", "levels": {"min": 1}}]}
            if (len(children) != 2 or children[0].get("conditions") != [
                    {"condition": "minecraft:match_tool", "predicate": predicate}]
                    or children[0].get("name") != NS + ":" + name
                    or children[1].get("name") != "neoecoae:cryotheum_crystal"
                    or children[1].get("functions") != [
                        {"enchantment": "minecraft:fortune", "formula": "minecraft:ore_drops",
                         "function": "minecraft:apply_bonus"}, {"function": "minecraft:explosion_decay"}]):
                problems.append(f"cold: {name} must preserve Silk Touch, Fortune and eco crystal drops")
        elif data.get("pools", [{}])[0].get("entries") != [
                {"type": "minecraft:item", "name": NS + ":cryotheum_ice_cream_block"}]:
            problems.append("cold: solid dessert must drop itself")
    # The liquid forms intentionally have no loot and no BlockItem. Their source ids overlap a food
    # or fluid name, so a lang-derived inventory cannot establish this distinction.
    for name in ("cryotheum_ice_cream", "dissolution_solution"):
        if os.path.exists(os.path.join(DATA_DIR, "loot_tables", "blocks", name + ".json")):
            problems.append(f"cold: liquid {name} must not acquire a solid-block loot table")
    for rel, values in (("ores/cryotheum", {NS + ":" + name for name in ores}),
                        ("ores", {"#forge:ores/cryotheum"})):
        path = os.path.join(RES, "data", "forge", "tags", "blocks", rel + ".json")
        if not os.path.isfile(path) or set(json.load(open(path, encoding="utf-8")).get("values", [])) != values:
            problems.append(f"cold: Forge block tag {rel} has incorrect members")
    # Still/flowing sprites are Java-only roots, outside ordinary model closure.
    sprites = {"block/dissolution_solution_still", "block/dissolution_solution_flow",
               "block/cryotheum_ice_cream_block"}
    atlas_path = os.path.join(RES, "assets", "minecraft", "atlases", "blocks.json")
    atlas = json.load(open(atlas_path, encoding="utf-8")) if os.path.isfile(atlas_path) else {}
    stitched = {entry.get("resource") for entry in atlas.get("sources", []) if entry.get("type") in ("single", "minecraft:single")}
    for sprite in sprites:
        if (NS + ":" + sprite not in stitched or f'id("{sprite}")' not in COLD_TEXT
                or not os.path.isfile(os.path.join(TEXTURE_DIR, sprite + ".png"))):
            problems.append(f"cold: fluid sprite {sprite} is missing a Java/atlas/PNG root")
    if ("minecraft:block/powder_snow" not in stitched
            or '"minecraft", "block/powder_snow"' not in COLD_TEXT):
        problems.append("cold: powder snow must reference vanilla's stitched sprite for still and flowing fluid")
    powder_tag = os.path.join(RES, "data", "c", "tags", "fluids", "powder_snow.json")
    if (not os.path.isfile(powder_tag)
            or set(json.load(open(powder_tag, encoding="utf-8")).get("values", [])) != {NS + ":powder_snow"}):
        problems.append("cold: c:powder_snow must include only our source fluid")
    bucket_cap = os.path.join(JAVA_DIR, "event", "PowderSnowBucketCapabilities.java")
    bucket_handler = os.path.join(JAVA_DIR, "items", "PowderSnowBucketFluidHandler.java")
    if (not os.path.isfile(bucket_cap) or not os.path.isfile(bucket_handler)
            or "Items.POWDER_SNOW_BUCKET" not in open(bucket_cap, encoding="utf-8").read()
            or "ForgeCapabilities.FLUID_HANDLER_ITEM" not in open(bucket_cap, encoding="utf-8").read()
            or "Items.BUCKET" not in open(bucket_handler, encoding="utf-8").read()):
        problems.append("cold: vanilla powder snow bucket capability/read-drain conversion is missing")
    bucket = json.load(open(os.path.join(MODEL_DIR, "item", "dissolution_bucket.json"), encoding="utf-8"))
    if bucket != {"parent": "forge:item/bucket_drip", "fluid": NS + ":dissolution_solution",
                  "loader": "forge:fluid_container"}:
        problems.append("cold: dissolution bucket must use Forge 47's fluid_container model")
    for name in ("cryotheum_ice_cream", "cryotheum_ice_cream_bucket"):
        model = json.load(open(os.path.join(MODEL_DIR, "item", name + ".json"), encoding="utf-8"))
        if model != {"parent": "minecraft:item/generated", "textures": {"layer0": NS + ":item/" + name}}:
            problems.append(f"cold: {name} must keep the delivered flat icon")
    # Exact source artwork, no local source-repository dependency needed by the gate.
    import hashlib
    delivered = {
        "block/cryotheum_ice_cream_block": "d9ca8e3983d4adb51ea69a92d362c5e5f011c798980d2a8ddd99604086da4615",
        "item/cryotheum_ice_cream": "e691bd623b47673890cc12ed555da0b377e11d89c40acf934786da6e2f71899a",
        "item/cryotheum_ice_cream_bucket": "3bf29a2b5a68ba1b9c12a6e378d3a1d51eb6c03bec96789ba9b1795b85213275",
    }
    for sprite, digest in delivered.items():
        path = os.path.join(TEXTURE_DIR, sprite + ".png")
        if not os.path.isfile(path) or hashlib.sha256(open(path, "rb").read()).hexdigest() != digest:
            problems.append(f"cold: {sprite} differs from the integrated source artwork")
    expected_recipes = {
        "cryotheum_ice_cream": {"type": "minecraft:crafting_shapeless", "category": "misc",
            "ingredients": [{"item": item} for item in ("minecraft:glass_bottle", "minecraft:sugar",
                                                        "neoecoae:cryotheum", "minecraft:snowball")],
            "result": {"count": 1, "item": NS + ":cryotheum_ice_cream"}},
        "cryotheum_ice_cream_bucket": {"type": "minecraft:crafting_shapeless", "category": "misc",
            "ingredients": [{"item": NS + ":cryotheum_ice_cream"}] * 4 + [{"item": "minecraft:bucket"}],
            "result": {"count": 1, "item": NS + ":cryotheum_ice_cream_bucket"}},
        "cryotheum_ice_cream_from_bucket": {"type": "minecraft:crafting_shapeless", "category": "misc",
            "ingredients": [{"item": NS + ":cryotheum_ice_cream_bucket"}] + [{"item": "minecraft:glass_bottle"}] * 4,
            "result": {"count": 4, "item": NS + ":cryotheum_ice_cream"}},
        "integrated_working_station/cryotheum_ice_cream": {"type": "neoecoae:integrated_working_station",
            "energy": 1000, "inputFluid": {"amount": 1000, "tag": "minecraft:water"},
            "inputItems": [{"count": 4, "item": "neoecoae:cryotheum"},
                           {"count": 2, "item": "minecraft:sugar"}, {"count": 2, "item": "minecraft:snowball"}],
            "fluidOutput": {"amount": 1000, "fluid": NS + ":cryotheum_ice_cream"}},
        "cooling/cryotheum_ice_cream": {"type": "neoecoae:cooling", "coolant": 10000,
            "input": {"amount": 100, "fluid": NS + ":cryotheum_ice_cream"}, "max_overclock": 8, "output": {}},
        "cooling/powder_snow": {"type": "neoecoae:cooling", "coolant": 6000,
            "input": {"amount": 100, "tag": "c:powder_snow"}, "max_overclock": 4,
            "output": {"amount": 100, "fluid": "minecraft:water"}},
    }
    for rel, expected_recipe in expected_recipes.items():
        path = os.path.join(RECIPE_DIR, rel + ".json")
        if not os.path.isfile(path) or json.load(open(path, encoding="utf-8")) != expected_recipe:
            problems.append(f"cold: {rel} must preserve quantities and the eco 20.5.10/1.20.1 schema")
    print("cold: 6 blocks, 7 items, 6 fluids, 3 fluid types; source art, loot, tags, bucket handler and 6 recipes checked")


def java_without_comments(text):
    """Remove comments while preserving string and character literal contents."""
    out = []
    i = 0
    state = "code"
    while i < len(text):
        pair = text[i:i + 2]
        if state == "code" and pair == "//":
            state = "line"
            i += 2
        elif state == "code" and pair == "/*":
            state = "block"
            out.extend("  ")
            i += 2
        elif state == "line" and text[i] in "\r\n":
            state = "code"
            out.append(text[i])
            i += 1
        elif state == "block" and pair == "*/":
            state = "code"
            out.extend("  ")
            i += 2
        elif state == "code" and text[i] == '"':
            state = "string"
            out.append(text[i])
            i += 1
        elif state == "code" and text[i] == "'":
            state = "char"
            out.append(text[i])
            i += 1
        elif state in ("string", "char") and text[i] == "\\":
            out.extend(text[i:i + 2])
            i += 2
        elif (state == "string" and text[i] == '"') or (state == "char" and text[i] == "'"):
            state = "code"
            out.append(text[i])
            i += 1
        else:
            out.append(" " if state in ("line", "block") else text[i])
            i += 1
    return "".join(out)


def check_runtime_wiring():
    def java(rel):
        return java_without_comments(open(os.path.join(JAVA_DIR, *rel.split("/")), encoding="utf-8").read())

    backup = java("items/BackupDriveItem.java")
    if not re.search(r"ItemStack\s+remaining\s*=\s*stack\.copy\(\)", backup):
        problems.append("runtime: backup drive must keep Inventory.add's mutated remainder")
    if "player.getInventory().add(remaining)" not in backup:
        problems.append("runtime: backup drive must insert the remainder copy, not the original stack")
    if not re.search(r"new ItemEntity\([^;]*\bremaining\)", backup, re.S):
        problems.append("runtime: backup drive must drop only the remaining stack")

    registration = java("Registration.java")
    if not re.search(r"List<RegistryObject<Item>>\s+SOURCE_TAB_ITEMS", registration):
        problems.append("runtime: source family needs a common SOURCE_TAB_ITEMS list")
    if "SOURCE_TAB_ITEMS.forEach(item -> output.accept(item.get()))" not in registration:
        problems.append("runtime: main creative tab does not output SOURCE_TAB_ITEMS")
    source = java("integration/arseng/SourceIntegration.java")
    for name in ("simplify_source_storage_matrix_housing", "simplify_source_growing_cell"):
        if f'Registration.SOURCE_TAB_ITEMS.add(items.register("{name}"' not in source:
            problems.append(f"runtime: source tab is missing {name}")
    if 'Registration.SOURCE_TAB_ITEMS.add(addCell(items, "simplify_source_storage_cell_"' not in source:
        problems.append("runtime: source cell ladder is missing from SOURCE_TAB_ITEMS")
    rungs = re.search(r'RUNG_NAMES\s*=\s*\{([^}]*)\}', source)
    rung_count = len(re.findall(r'"[^"]+"', rungs.group(1))) if rungs else 0
    if rung_count != 5:
        problems.append(f"runtime: source tab must publish five cell rungs, found {rung_count}")
    if re.search(r"\bTAB_ITEMS\b", source):
        problems.append("runtime: SourceIntegration must publish through Registration's common list")

    supply = java("items/EcoSupplyCellItem.java")
    if "private final ResourceLocation driveModel" not in supply or "getDriveModel()" not in supply:
        problems.append("runtime: EcoSupplyCellItem must retain its scripted drive model")
    builder = java("integration/kubejs/EcoSupplyCellBuilder.java")
    if not re.search(r"this\.id\.toString\(\),\s*this\.driveModel\)", builder):
        problems.append("runtime: EcoSupplyCellBuilder does not pass its drive model into the item")
    client = java("integration/kubejs/ScriptedMatrixClientModels.java")
    mapping = client.split("public static void registerCellModels", 1)[1].split(
        "public static void registerAdditionalModels", 1)[0]
    if "EcoSupplyCellItem" in mapping:
        problems.append("runtime: EcoSupplyCellBuilder must remain the sole owner of its default drive model")
    additional = client.split("public static void registerAdditionalModels", 1)[1].split(
        "public static int registerScriptedCellModels", 1)[0]
    if ("item instanceof EcoSupplyCellItem supply" not in additional
            or "event.register(supply.getDriveModel())" not in additional):
        problems.append("runtime: custom eco supply drive models are not registered as additional models")

    config = open(os.path.join(JAVA_DIR, "config", "NeoECOPrototypeServerConfig.java"),
                  encoding="utf-8").read()
    assembler = config.split('builder.push("processor_assembler")', 1)[1].split("builder.pop();", 1)[0]
    if any(promise in assembler for promise in (
            "Changes apply after /reload", "改动后执行 /reload 生效")):
        problems.append("runtime: EC9 SERVER config still promises /reload")
    if "Changes apply after restarting the server." not in assembler or "改动后请重启服务端生效" not in assembler:
        problems.append("runtime: EC9 SERVER config must explain the restart requirement in both languages")
    changelog = open(os.path.join(os.path.dirname(os.path.dirname(os.path.dirname(RES))),
                                  "CHANGELOG.md"), encoding="utf-8").read()
    if "配方禁用项会在 `/reload` 后生效" in changelog or "不会重载 Forge SERVER 配置" not in changelog:
        problems.append("runtime: CHANGELOG still gives the wrong SERVER config reload advice")
    print(f"runtime wiring: backup remainder, {2 + rung_count} source tab items,"
          " supply-cell model bake and SERVER restart docs checked")


def check_type_fee_parity():
    """The shipped item/fluid matrix rungs must not reserve the whole cell for types.

    eco charges bytesPerType once per type for the life of the cell. 1.21.1 prices that at
    bytes / (5 x totalTypes), so filling 256 types spends 20% of the cell. This line used to
    give PrototypeCellItem a hard-coded bytes >> 8, which spends 100% at the same type cap.
    The chemical family is the deliberate exception: 25 types at bytes >> 8, as on 1.21.1.
    """
    def java(rel):
        return java_without_comments(open(os.path.join(JAVA_DIR, *rel.split("/")), encoding="utf-8").read())

    fee = java("items/SimplifyStorageCellItem.java")
    if "bytes / (5L * Math.max(1, totalTypes))" not in fee:
        problems.append("type fee: typeFee must price a full type cap at 20% of the cell")
    if "1 << 12, 256" in fee or "bytes / 256" in fee:
        problems.append("type fee: a SimplifyStorageCellItem constructor still uses bytes / 256")

    cell = java("PrototypeCellItem.java")
    marker = "long bytes, int totalTypes) {"
    default_body = cell.split(marker, 1)[1].split("}", 1)[0] if marker in cell else ""
    if "SimplifyStorageCellItem.typeFee(bytes, totalTypes)" not in default_body:
        problems.append("type fee: PrototypeCellItem's default constructor must use typeFee")
    if "bytes >> 8" in default_body:
        problems.append("type fee: PrototypeCellItem default still uses bytes >> 8 (100% at 256 types)")
    if "int bytesPerType) {" not in cell:
        problems.append("type fee: PrototypeCellItem needs an explicit per-type constructor for chemistry")

    appmek = java("integration/appmek/AppMekIntegration.java")
    if "bytes, TOTAL_TYPES, (int) (bytes >> 8)" not in appmek:
        problems.append("type fee: chemical rungs must pass their own bytes >> 8 explicitly")
    chem = java("integration/kubejs/ChemicalMatrixSupport.java")
    if "totalTypes(), bytesPerTypeFor(bytes)" not in chem:
        problems.append("type fee: scripted chemical cells must pass bytesPerTypeFor(bytes)")
    print("type fee: item/fluid/pigmee/source rungs reserve 20% at full cap; chemistry keeps bytes >> 8")


def check_eco_baseline():
    """The floor and the shipped sources must agree on the 20.5.11 package layout."""
    root = os.path.dirname(os.path.dirname(os.path.dirname(RES)))
    props = open(os.path.join(root, "gradle.properties"), encoding="utf-8").read()
    if "eco_version=20.5.11" not in props:
        problems.append("eco baseline: gradle.properties must pin 20.5.11")
    toml = open(os.path.join(RES, "META-INF", "mods.toml"), encoding="utf-8").read()
    if 'versionRange = "[20.5.11,)"' not in toml:
        problems.append("eco baseline: mods.toml must floor eco at [20.5.11,)")
    old_packages = (
        ("items/InfiniteConcreteCellHandler.java", "cn.dancingsnow.neoecoae.crafting."),
        ("integration/jei/NeoECOPrototype1201JeiPlugin.java",
         "cn.dancingsnow.neoecoae.integration.xei."),
    )
    for rel, old in old_packages:
        source = open(os.path.join(JAVA_DIR, *rel.split("/")), encoding="utf-8").read()
        if old in source:
            problems.append(f"eco baseline: {rel} still imports the pre-20.5.11 package {old}")
    print("eco baseline: 20.5.11 floor and grid.* / integration.common.* packages checked")


def check_all_items_fluid_keys():
    """The creative all-items cell lists fluids as well as items, source-normalised, no music key."""
    handler = java_without_comments(open(os.path.join(
        JAVA_DIR, "items", "AllItemsCreativeCellHandler.java"), encoding="utf-8").read())
    for needle in ("List<AEKey> cachedKeys", "List<AEKey> keys()", "LinkedHashSet<>",
                   "BuiltInRegistries.FLUID.keySet()", "AEFluidKey.of(new FluidStack(fluid, 1))",
                   "instanceof FlowingFluid flowing ? flowing.getSource() : fluid",
                   "what != null && NAMESPACES.contains(what.getId().getNamespace())"):
        if needle not in handler:
            problems.append(f"all-items cell: handler lost {needle}")
    if "BaseFlowingFluid" in handler:
        problems.append("all-items cell: BaseFlowingFluid is a NeoForge 1.21 class, absent on Forge 1.20.1")
    item = java_without_comments(open(os.path.join(
        JAVA_DIR, "items", "AllItemsCreativeCellItem.java"), encoding="utf-8").read())
    for needle in ("Set<AEKeyType> getKeyTypes()", "key.getType()", "for (AEKey key :"):
        if needle not in item:
            problems.append(f"all-items cell: item lost {needle}")
    if "MusicKey" in handler or "MusicKey" in item or "data_energistics" in handler:
        problems.append("all-items cell: this line has no data_energistics music key - do not list one")
    print("all-items cell: items + source-normalised fluids, dynamic getKeyTypes, no music key checked")


def check_emi_integration():
    """EMI is optional: compile-time only, no extends, no mods.toml entry, recipes wired."""
    root = os.path.dirname(os.path.dirname(os.path.dirname(RES)))
    build = open(os.path.join(root, "build.gradle"), encoding="utf-8").read()
    for needle in ('compileOnly fg.deobf("local:emi:1.1.24")',
                   'runtimeOnly fg.deobf("local:emi:1.1.24")'):
        if needle not in build:
            problems.append(f"EMI: build.gradle lost {needle}")
    toml = open(os.path.join(RES, "META-INF", "mods.toml"), encoding="utf-8").read()
    if 'modId = "emi"' in toml:
        problems.append("EMI: mods.toml must not require EMI - the plugin is discovered reflectively")

    def java(rel):
        return java_without_comments(open(os.path.join(JAVA_DIR, *rel.split("/")), encoding="utf-8").read())

    plugin = java("integration/emi/NeoECOPrototype1201EmiPlugin.java")
    for needle in ("@EmiEntrypoint", "implements EmiPlugin", "dev.emi.emi.api.EmiPlugin",
                   "NeoECOAEEmiPlugin.MULTIBLOCK", "new MultiblockEmiRecipe(SimplifyStorageDefinition.L1)",
                   "new MultiblockEmiRecipe(SimplifyComputationDefinition.L1)",
                   "new MultiblockEmiRecipe(SimplifyCraftingDefinition.L1)",
                   'id("processor_assembler")', 'id("ec9_processor_assembler")'):
        if needle not in plugin:
            problems.append(f"EMI: plugin lost {needle}")
    if "ProcessorAssemblerRecipes.derived(" in plugin:
        problems.append("EMI: plugin must not add derived recipes twice - the reload listener injects them")
    if "extends " in plugin:
        problems.append("EMI: plugin extends a third-party class - Forge would force-load it without EMI")
    recipe = java("integration/emi/ProcessorAssemblerEmiRecipe.java")
    if "implements EmiRecipe" not in recipe or "extends " in recipe:
        problems.append("EMI: recipe wrapper must implement EmiRecipe and never extend a third-party class")
    for lang in ("en_us.json", "zh_cn.json"):
        text = open(os.path.join(RES, "assets", NS, "lang", lang), encoding="utf-8").read()
        for key in ("emi.category.neoecoprototype1201.processor_assembler",
                    "emi.category.neoecoprototype1201.ec9_processor_assembler"):
            if key not in text:
                problems.append(f"EMI: {lang} lost {key}")
    print("EMI: optional flatDir dependency, implements-only plugin, 3 multiblocks and 2 categories checked")


def check_optional_upgrade_mixins():
    """The two addon upgrade mixins must stay pseudo and match the 1.20.1 bytecode shape."""
    cfg = json.load(open(os.path.join(RES, "neoecoprototype1201.mixins.json"), encoding="utf-8"))
    for name in ("AdvancedAEPatternUpgradeMixin", "ExtendedAEPatternUpgradeMixin"):
        if name not in cfg.get("mixins", []):
            problems.append(f"mixin config: {name} is not registered")

    def java(rel):
        return java_without_comments(open(os.path.join(JAVA_DIR, *rel.split("/")), encoding="utf-8").read())

    adv = java("mixin/AdvancedAEPatternUpgradeMixin.java")
    for needle in (
            "@Pseudo",
            "net.pedroksl.advanced_ae.common.items.AdvPatternProviderUpgradeItem",
            'method = "useOn", require = 0',
            'method = "m_6225_", require = 0',
            "Addons;isLoaded()Z",
            "ExtendedAEPlugin;isEntityProvider(Ljava/lang/Class;)Z",
            "ExtendedAEPlugin;isPartProvider(Ljava/lang/Class;)Z",
            "com.glodblock.github.extendedae.common.tileentities.TileExPatternProvider",
            "com.glodblock.github.extendedae.common.parts.PartExPatternProvider"):
        if needle not in adv:
            problems.append(f"AdvancedAEPatternUpgradeMixin lost {needle}")

    ext = java("mixin/ExtendedAEPatternUpgradeMixin.java")
    for needle in ("@Pseudo", "com.glodblock.github.extendedae.common.items.ItemUpgrade",
                   'method = "useOn", require = 0',
                   'method = "m_6225_", require = 0',
                   "Ljava/lang/Object;getClass()Ljava/lang/Class;"):
        if needle not in ext:
            problems.append(f"ExtendedAEPatternUpgradeMixin lost {needle}")
    for ordinal in ("ordinal = 0", "ordinal = 1", "ordinal = 2"):
        if ext.count(ordinal) != 2:
            problems.append(f"ExtendedAEPatternUpgradeMixin needs {ordinal} twice (dev + SRG method names)")
    if "IPart;getClass" in ext:
        problems.append("ExtendedAEPatternUpgradeMixin仍用 1.21 的 IPart.getClass 形状；1.20 jar 全是 Object.getClass")

    norm = java("integration/ae2/PatternProviderUpgradeTarget.java")
    for needle in ("SimplifyPatternProviderBlockEntity.class", "PatternProviderBlockEntity.class",
                   "SimplifyPatternProviderPart.class", "PatternProviderPart.class"):
        if needle not in norm:
            problems.append(f"PatternProviderUpgradeTarget lost {needle}")
    print("optional upgrade mixins: AAE gate/predicates, EAE three getClass ordinals, target normalizer checked")


def check_optional_integration_isolation():
    """eco's @Integration gate only works if ordinary code never resolves its entry class.

    Forge transforms event subscribers before eco decides which integrations to instantiate. A direct
    UniversalIntegration field read therefore loads that class without OmniCells present, and class
    verification reaches AEUniversalCellItem through our cell items' superclass chain. SourceIntegration
    has the same optional-dependency boundary even though arseng's dev runtime is intentionally absent.
    """
    root = os.path.dirname(os.path.dirname(os.path.dirname(RES)))
    gated = {
        "UniversalIntegration": "integration/ae2omnicells/UniversalIntegration.java",
        "SourceIntegration": "integration/arseng/SourceIntegration.java",
    }
    gated_files = set()
    for name, rel in gated.items():
        path = os.path.join(root, "src", "main", "java", "cn", "dancingsnow", NS, *rel.split("/"))
        gated_files.add(os.path.normpath(path))
        if not os.path.isfile(path) or not re.search(r"\bclass\s+" + name + r"\b", open(path, encoding="utf-8").read()):
            problems.append(f"optional integration anchor missing: {rel}")
    scanned = 0
    for folder, _, files in os.walk(os.path.join(root, "src", "main", "java")):
        for filename in sorted(files):
            if not filename.endswith(".java"):
                continue
            path = os.path.join(folder, filename)
            rel = os.path.relpath(path, os.path.join(root, "src", "main", "java")).replace(os.sep, "/")
            if os.path.normpath(path) in gated_files:
                continue
            scanned += 1
            code = java_without_comments(open(path, encoding="utf-8").read())
            for name, owner in gated.items():
                if re.search(r"\b" + name + r"\b", code):
                    problems.append(f"{rel}: directly references gated integration {name}; "
                                    f"publish through Registration's common list instead ({owner})")
    print(f"optional integrations: {scanned} Java files scanned outside the two gated entry classes")


def check_assembler_progress_and_speed():
    """The 1.21.1 processor assembler's progress bar is driven by @GuiSync(2) on craftProgress,
    and its speed-card curve needs both an AE2 upgrade allowance per machine item and a
    stream-synced animation renderer. A plain menu field never reaches the client, and without
    Upgrades.add the L1 machine silently rejects speed cards."""
    menu = os.path.join(JAVA_DIR, "menu", "ProcessorAssemblerMenu.java")
    text = open(menu, encoding="utf-8").read() if os.path.isfile(menu) else ""
    if "@GuiSync(2)" not in text or "craftProgress =" not in text:
        problems.append("ProcessorAssemblerMenu: craftProgress must be @GuiSync(2) for the client progress bar")

    proto = open(os.path.join(JAVA_DIR, "Prototype1201.java"), encoding="utf-8").read()
    for item, card, count in (
            ("SIMPLIFY_STONECUTTING_ASSEMBLER_BLOCK", "SPEED_CARD", "5"),
            ("SIMPLIFY_STONECUTTING_ASSEMBLER_BLOCK", "ENERGY_CARD", "5"),
            ("EC9_PROCESSOR_ASSEMBLER_BLOCK", "SPEED_CARD", "6"),
            ("EC9_PROCESSOR_ASSEMBLER_BLOCK", "ENERGY_CARD", "5")):
        if not re.search(r"Upgrades\.add\(\s*appeng\.core\.definitions\.AEItems\." + card
                         + r"\.asItem\(\),\s*ModRegistration\." + item
                         + r"\.get\(\)\.asItem\(\),\s*" + count + r"\b", proto):
            problems.append(f"Prototype1201: missing Upgrades.add({card}, {item}, {count})")

    be = os.path.join(JAVA_DIR, "blockentity", "crafting", "SimplifyStonecuttingAssemblerBlockEntity.java")
    text = open(be, encoding="utf-8").read() if os.path.isfile(be) else ""
    for token in ("SPEED_RATE = {10, 13, 17, 20, 25, 50, 100}",
                  "animationSpeed = (byte) SPEED_RATE[cards]",
                  "protected boolean readFromStream(FriendlyByteBuf buf)",
                  "protected void writeToStream(FriendlyByteBuf buf)",
                  "onMainNodeStateChanged"):
        if token not in text:
            problems.append(f"SimplifyStonecuttingAssemblerBlockEntity: missing {token}")
    if re.search(r"@Override\s+public CompoundTag getUpdateTag\(\)", text):
        problems.append("SimplifyStonecuttingAssemblerBlockEntity: must not override getUpdateTag() "
                        "(any extra key breaks AEBaseBlockEntity.load()'s #upd-only fast path and "
                        "clears the client's grid on markForUpdate())")
    if 'if (tag.contains("manualGrid"))' not in text:
        problems.append("SimplifyStonecuttingAssemblerBlockEntity: loadTag must guard inventory loads")

    block = os.path.join(JAVA_DIR, "block", "crafting", "SimplifyStonecuttingAssemblerBlock.java")
    btext = open(block, encoding="utf-8").read() if os.path.isfile(block) else ""
    if "extends MolecularAssemblerBlock" in btext:
        problems.append("SimplifyStonecuttingAssemblerBlock: extending AE2's MolecularAssemblerBlock "
                        "crashes markForUpdate() with ClassCastException on our standalone BE")
    if "extends AEBaseEntityBlock<SimplifyStonecuttingAssemblerBlockEntity>" not in btext or \
            "updateBlockStateFromBlockEntity(BlockState state," not in btext:
        problems.append("SimplifyStonecuttingAssemblerBlock: must drive POWERED via its own BE")

    tesr = os.path.join(JAVA_DIR, "client", "renderer", "blockentity", "SimplifyAssemblerTESR.java")
    if not os.path.isfile(tesr):
        problems.append("missing SimplifyAssemblerTESR.java")
    client = open(os.path.join(JAVA_DIR, "Prototype1201Client.java"), encoding="utf-8").read()
    for be_type in ("STONECUTTING_ASSEMBLER", "EC9_ASSEMBLER"):
        if not re.search(r"registerBlockEntityRenderer\(ModBlockEntities\." + be_type
                         + r"\.get\(\),\s*cn\.dancingsnow\.neoecoprototype1201\.client\.renderer\.blockentity\.SimplifyAssemblerTESR::new\)",
                         client):
            problems.append(f"Prototype1201Client: SimplifyAssemblerTESR not registered for {be_type}")
    print("assembler progress bar, speed-card allowances and animation renderer checked")


def check_derived_processor_recipes():
    """1.21.1 injects inscriber-derived processor recipes into the manager on TagsUpdatedEvent
    (SERVER_DATA_LOAD), after tags bind but before the recipe packet goes out. That single set is
    what the L1 assembler, EC9, eco's L1 workstation card and JEI/EMI all consume; deriving only
    for EC9 in the viewers leaves the L1 workstation without those recipes."""
    rel = "recipe/ProcessorAssemblerRecipeReloadListener.java"
    path = os.path.join(JAVA_DIR, *rel.split("/"))
    if not os.path.isfile(path):
        problems.append(f"missing {rel}")
    else:
        listener = java_without_comments(open(path, encoding="utf-8").read())
        for token in ("TagsUpdatedEvent.UpdateCause.SERVER_DATA_LOAD",
                      "AddReloadListenerEvent", "event.getServerResources()",
                      "ServerLifecycleHooks.getCurrentServer()", "ServerAboutToStartEvent",
                      "ProcessorAssemblerRecipes.derivedRecipes(manager)",
                      "manager.replaceRecipes(recipes)"):
            if token not in listener:
                problems.append(f"{rel}: missing {token}")
    main_java = java_without_comments(open(os.path.join(JAVA_DIR, "Prototype1201.java"), encoding="utf-8").read())
    for hook in ("ProcessorAssemblerRecipeReloadListener::onAddReloadListener",
                 "ProcessorAssemblerRecipeReloadListener::onTagsUpdated",
                 "ProcessorAssemblerRecipeReloadListener::onServerAboutToStart"):
        if hook not in main_java:
            problems.append(f"Prototype1201: {hook} not registered")
    recipes = java_without_comments(open(os.path.join(JAVA_DIR, "recipe", "ProcessorAssemblerRecipes.java"),
                                         encoding="utf-8").read())
    for token in ("derivedRecipes(RecipeManager manager)", '"derived/inscriber/"',
                  "inscribedFrom.putIfAbsent", "ambiguous", "getCount() != 1"):
        if token not in recipes:
            problems.append(f"ProcessorAssemblerRecipes: missing {token}")
    support = java_without_comments(open(os.path.join(JAVA_DIR, "registration",
                                                      "ProcessorAssemblyWorkstationSupport.java"),
                                         encoding="utf-8").read())
    if '!id.getPath().startsWith("ec9_processor_assembler/")' not in support:
        problems.append("ProcessorAssemblyWorkstationSupport: isL1Recipe must admit derived/inscriber ids")
    for plugin in ("integration/jei/NeoECOPrototype1201JeiPlugin.java",
                   "integration/emi/NeoECOPrototype1201EmiPlugin.java"):
        text = java_without_comments(open(os.path.join(JAVA_DIR, *plugin.split("/")), encoding="utf-8").read())
        if "ProcessorAssemblerRecipes.derived(" in text:
            problems.append(f"{plugin}: must not add derived recipes twice - the reload listener injects them")
    print("inscriber-derived recipes injected into the manager for L1/EC9/workstation checked")


def check_singularity_tooltip():
    """1.21.1's singularity cell hover text states rate, not-started, stock, total grown, elapsed
    and a Shift hint for exact ticks. The 1.20.1 port originally kept only the stock line."""
    keys = ("singularity_rate", "singularity_rate_named", "singularity_not_started",
            "singularity_stock", "singularity_total", "singularity_elapsed",
            "singularity_elapsed_ticks", "singularity_shift_hint")
    for loc in ("en_us", "zh_cn"):
        ours = json.load(open(os.path.join(ASSET_DIR, "lang", loc + ".json"), encoding="utf-8"))
        ref = REF_LANG_SNIPPET[loc]
        for key in keys:
            full = "tooltip." + NS + "." + key
            expected = ref.get("tooltip.neoecoprototype." + key)
            if expected is None or ours.get(full) != expected:
                problems.append(f"{loc}: {full} differs from 1.21.1 ({ours.get(full)!r} vs {expected!r})")
    java = java_without_comments(open(os.path.join(JAVA_DIR, "items", "SimplifySingularityCellItem.java"),
                                      encoding="utf-8").read())
    for token in ("singularity_rate", "singularity_not_started", "singularity_stock",
                  "singularity_total", "singularity_elapsed", "singularity_elapsed_ticks",
                  "singularity_shift_hint", "formatTicks", "batchesProduced",
                  "Screen.hasShiftDown()", "FMLEnvironment.dist"):
        if token not in java:
            problems.append(f"SimplifySingularityCellItem: tooltip lost {token}")
    print("singularity cell hover text matches 1.21.1 in both languages checked")


def check_tooltip_handler():
    """1.21.1's SimplifyTooltipHandler displays .desc lines through ItemTooltipEvent, including the
    purple creative migration drive line. This line had the language keys but no handler at all."""
    handler = os.path.join(JAVA_DIR, "tooltip", "SimplifyTooltipHandler.java")
    if not os.path.isfile(handler):
        problems.append("missing tooltip/SimplifyTooltipHandler.java")
    else:
        text = java_without_comments(open(handler, encoding="utf-8").read())
        for token in ("ItemTooltipEvent", "BuiltInRegistries.ITEM.getKey", "TooltipLines.split",
                      "NAME_THEME_TIER_L9", "migration_drive_creative", "ChatFormatting.BLUE",
                      "simplify_structure_expansion_card"):
            if token not in text:
                problems.append(f"SimplifyTooltipHandler: missing {token}")
    client = java_without_comments(open(os.path.join(JAVA_DIR, "Prototype1201Client.java"), encoding="utf-8").read())
    if "SimplifyTooltipHandler::onItemTooltip" not in client:
        problems.append("Prototype1201Client: ItemTooltipEvent listener not registered")
    if ("EventPriority.LOWEST" not in client
            or "SimplifyTooltipHandler::onItemTooltipFont" not in client
            or "onItemTooltipFont" not in text):
        problems.append("the empty onItemTooltipFont stub must stay registered at LOWEST as the guard anchor")
    # 1.21.1's final call on issue #24 (2026-12-31): the Unicode-font unification experiment was removed
    # outright. The guard forbids its revival, mirroring TooltipFontRemovalTest upstream.
    for name in ("TooltipFontStyle.java", "TooltipTypography.java"):
        if os.path.isfile(os.path.join(JAVA_DIR, "tooltip", name)):
            problems.append(f"tooltip/{name} must stay deleted (1.21.1 removed the font experiment)")
    folder = os.path.join(JAVA_DIR, "tooltip")
    for name in os.listdir(folder):
        if name.endswith(".java"):
            body = java_without_comments(open(os.path.join(folder, name), encoding="utf-8").read())
            for token in ("withFont(", "minecraft:uniform", "TooltipFontStyle", "TooltipTypography"):
                if token in body:
                    problems.append(f"tooltip/{name}: font rewrite token {token} must not return")
    if "tooltip.set(" in text:
        problems.append("SimplifyTooltipHandler: onItemTooltipFont must stay an empty stub (no tooltip.set)")
    keys = [
        "item.neoecoprototype.pigmee_storage_cell.desc",
        "item.neoecoprototype.pigmee_storage_matrix_housing.desc",
        "item.neoecoprototype.simplify_concrete_storage_cell.desc",
        "item.neoecoprototype.all_items_creative_cell.desc",
        "item.neoecoprototype.pattern_generator.desc",
        "item.neoecoprototype.simplify_small_bulk_storage_cell.desc",
        "item.neoecoprototype.simplify_storage_component_4m.desc",
        "item.neoecoprototype.backup_drive.desc",
        "item.neoecoprototype.migration_drive_creative.desc",
        "item.neoecoprototype.not_implemented",
        "item.neoecoprototype.fumo_doll_yang120_cpu.desc",
        "item.neoecoprototype.simplify_crafting_unit.desc",
        "item.neoecoprototype.simplify_stonecutting_assembler.desc",
        "item.neoecoprototype.ec9_processor_assembler.desc",
        "item.neoecoprototype.simplify_storage_interface.desc",
        "item.neoecoprototype.simplify_computation_interface.desc",
        "item.neoecoprototype.simplify_crafting_interface.desc",
        "item.neoecoprototype.simplify_structure_expansion_card.desc",
        "card.neoecoprototype.expansion.bagged",
        "card.neoecoprototype.expansion.bagged_dropped",
        "card.neoecoprototype.expansion.upgraded",
        "card.neoecoprototype.migration.upgraded",
    ]
    for loc in ("en_us", "zh_cn"):
        ours = json.load(open(os.path.join(ASSET_DIR, "lang", loc + ".json"), encoding="utf-8"))
        ref = REF_LANG_SNIPPET[loc]
        for key in keys:
            full = key.replace("neoecoprototype.", NS + ".")
            if ours.get(full) != ref.get(key):
                problems.append(f"{loc}: {full} differs from 1.21.1")
    # The expansion card follows 1.21.1's short grouped-line layout (yellow [Group] headers, no §),
    # but its last two lines describe this line's actual behaviour: old blocks go back to inventory
    # and the card is never consumed, unlike 1.21.1's staged drive backup.
    for loc in ("en_us", "zh_cn"):
        ours = json.load(open(os.path.join(ASSET_DIR, "lang", loc + ".json"), encoding="utf-8"))
        card = ours.get("item." + NS + ".simplify_structure_expansion_card.desc", "")
        lines = card.split("\n")
        if "\u00a7" in card or len(lines) < 12 or not any(l.startswith("[") for l in lines):
            problems.append(f"{loc}: expansion card desc lost its short [Group] line layout")
    # Every key the handler can ask for must exist in both languages.
    text = java_without_comments(open(handler, encoding="utf-8").read()) if os.path.isfile(handler) else ""
    if 'line.startsWith("[")' not in text:
        problems.append("SimplifyTooltipHandler: lost the [Group] header colouring branch")
    for key in sorted(set(re.findall(r'"item\.' + re.escape(NS) + r'\.[a-z0-9_.]+"', text))):
        for loc in ("en_us", "zh_cn"):
            ours = json.load(open(os.path.join(ASSET_DIR, "lang", loc + ".json"), encoding="utf-8"))
            if key.strip('"') not in ours:
                problems.append(f"{loc}: handler asks for missing {key}")
    print(f"ItemTooltipEvent description handler and {len(keys)} language lines checked")


def check_wireless_link():
    """The wireless link card + WirelessLinks core ported from 1.21.1, with the 1.20.1 substitutions:
    level SavedData instead of a NeoForge attachment, stack tag instead of DataComponents, and the
    subsystem-channel-module / communication-core branches stripped (their LDLib2 panel does not exist
    on 1.20.1). The card must keep every AE2 bookkeeping gate the upstream class was built around."""
    links = java_without_comments(open(os.path.join(JAVA_DIR, "event", "WirelessLinks.java"),
                                       encoding="utf-8").read())
    for token in ("SWEEP_TICKS = 100", "REBUILD_COOLDOWN_TICKS = 100", "MAX_REBUILD_ATTEMPTS = 5",
                  "WAKE_BURST_TICKS = 20", "MERGE_VERIFY_TICKS = 4",
                  "GridHelper.createConnection", "connection.isInWorld()", "held.destroy()",
                  "setForcedChannelMode", "getAdHocNetworkChannels", "ControllerBlockEntity",
                  "IGridConnectedBlockEntity", "extractAEPower", "SavedData", "computeIfAbsent",
                  "chunkIsHere", "getChunkNow", "ServerTaskUtil.executeIfServerRunning",
                  "starvationRisk", "fullLanding", "verifyUntil", "urgentUntil",
                  "physicallyWiredTogether", "isController"):
        if token not in links:
            problems.append(f"WirelessLinks: missing {token}")
    # The module/tower family is deliberately absent; its BE classes must not be referenced either.
    for forbidden in ("WirelessChannelModuleBlockEntity", "CommunicationCoreBlockEntity"):
        if forbidden in links:
            problems.append(f"WirelessLinks: references unported family class {forbidden}")
    card = java_without_comments(open(os.path.join(JAVA_DIR, "items", "WirelessLinkCardItem.java"),
                                      encoding="utf-8").read())
    for token in ("linkCardEndpoint", "linkCardMode", "MODE_DISCONNECT", "CustomModelData",
                  "uniqueMarkedCard", "stillMarkedOnPlayer", "toggleMode", "bindReply",
                  "raiseModeReply", "endpointIsGone", "readGroup"):
        if token not in card:
            problems.append(f"WirelessLinkCardItem: missing {token}")
    config = java_without_comments(open(os.path.join(JAVA_DIR, "config",
                                                     "NeoECOPrototypeServerConfig.java"),
                                        encoding="utf-8").read())
    for token in ("WIRELESS_LINKS", "WIRELESS_MAX_LINKS_PER_DEVICE", "WIRELESS_MAX_RANGE_BLOCKS",
                  "WIRELESS_ALLOW_CROSS_DIMENSION", "WIRELESS_AE_PER_LINK_PER_TICK"):
        if token not in config:
            problems.append(f"config: missing {token}")
    main = java_without_comments(open(os.path.join(JAVA_DIR, "Prototype1201.java"),
                                      encoding="utf-8").read())
    for token in ("WirelessLinks.processAutoConnect", "WirelessLinks.sweep",
                  "WirelessLinks.wakeChunk", "WirelessLinks.noteBlockBroken",
                  "WirelessLinks.queueAutoConnect", "ChunkEvent.Load",
                  "BlockEvent.BreakEvent", "BlockEvent.EntityPlaceEvent"):
        if token not in main:
            problems.append(f"Prototype1201: missing wireless hook {token}")
    card_lang = [
        "item." + NS + ".wireless_link_card",
        "item." + NS + ".wireless_link_card.tooltip",
        "item." + NS + ".wireless_link_card.mode",
        "item." + NS + ".wireless_link_card.holds",
        "item." + NS + ".wireless_link_card.disabled",
        "item." + NS + ".wireless_link_card.balance_none",
        "gui." + NS + ".wireless_link.mode_connect",
        "gui." + NS + ".wireless_link.mode_disconnect",
        "gui." + NS + ".wireless_link.link_failed",
        "gui." + NS + ".wireless_link.channels",
        "gui." + NS + ".wireless_link.channels_none",
        "gui." + NS + ".wireless_link.dropped",
        "gui." + NS + ".wireless_link.carries_none",
    ]
    for loc in ("en_us", "zh_cn"):
        ours = json.load(open(os.path.join(ASSET_DIR, "lang", loc + ".json"), encoding="utf-8"))
        for key in card_lang:
            if key not in ours:
                problems.append(f"{loc}: wireless card asks for missing {key}")
    # The unported module ingredient was substituted, not dropped: the recipe must keep five ingredients
    # and the AE2 wireless booster must stand in the module's slot.
    recipe = json.load(open(os.path.join(RES, "data", NS, "recipes", "wireless_link_card.json"),
                            encoding="utf-8"))
    keys = sorted(recipe.get("key", {}))
    if keys != ["A", "B", "C", "D", "E"]:
        problems.append("wireless_link_card recipe: expected the A..E key set")
    elif recipe["key"]["D"]["item"] != "ae2:wireless_booster":
        problems.append("wireless_link_card recipe: slot D must hold the ae2:wireless_booster"
                        " substitute for the unported subsystem channel module")
    elif recipe["result"].get("item") != NS + ":wireless_link_card":
        problems.append("wireless_link_card recipe: 1.20.1 expects result.item")
    print(f"wireless link core and {len(card_lang)} language lines checked")


def check_lightning_family():
    """The charged green crystal lattice and the ae2lt lightning self-supply matrix. 1.20.1 has no
    data components (the two lightning budgets ride the cell stack's NBT) and no null-supplier
    registration (an inert stand-in item constructs when ae2lt is absent), and the ae2lt classes are
    named only inside method bodies behind ModList.isLoaded("ae2lt") per AGENTS §2."""
    keys = java_without_comments(open(os.path.join(JAVA_DIR, "integration", "lightning",
                                                  "LightningKeys.java"),
                                      encoding="utf-8").read())
    for token in ("com.moakiee.ae2lt.me.key.LightningKey.HIGH_VOLTAGE",
                  "com.moakiee.ae2lt.me.key.LightningKey.EXTREME_HIGH_VOLTAGE",
                  "ModList.get().isLoaded(\"ae2lt\")"):
        if token not in keys:
            problems.append(f"LightningKeys: missing {token}")
    cells = java_without_comments(open(os.path.join(JAVA_DIR, "items", "LightningSelfSupplyCell.java"),
                                       encoding="utf-8").read())
    for token in ("saturatingAdd", "neoecoae$visitExactAmounts",
                  "Budget.load", "neoecoprototype1201:lightning_budget",
                  "LightningSelfSupplyCells.register"):
        if token not in cells:
            problems.append(f"LightningSelfSupplyCell: missing {token}")
    clock = java_without_comments(open(os.path.join(JAVA_DIR, "items", "LightningSelfSupplyCells.java"),
                                       encoding="utf-8").read())
    if "REFILL_TICKS = 600" not in clock or "onServerTick" not in clock:
        problems.append("LightningSelfSupplyCells: refill clock lost its 600-tick pass")
    charged = java_without_comments(open(os.path.join(JAVA_DIR, "items",
                                                      "ChargedGreenCrystalMatrixItem.java"),
                                         encoding="utf-8").read())
    for token in ("ae2lt.natural_weather_lightning", "DISCHARGE_DAMAGE = 5.0F", "setDamage(0.0F",
                  "getPersistentData", "awardEnergizedPlayerAdvancement", "grantNaturalOverloadDust",
                  "dischargeInjuryChance"):
        if token not in charged:
            problems.append(f"ChargedGreenCrystalMatrixItem: missing {token}")
    reg = java_without_comments(open(os.path.join(JAVA_DIR, "Registration.java"),
                                     encoding="utf-8").read())
    for token in ("ae2ltLoaded()", "LIGHTNING_SELF_SUPPLY_MATRIX", "CHARGED_GREEN_CRYSTAL_MATRIX"):
        if token not in reg:
            problems.append(f"Registration: missing {token}")
    config = java_without_comments(open(os.path.join(JAVA_DIR, "config",
                                                     "NeoECOPrototypeServerConfig.java"),
                                        encoding="utf-8").read())
    for token in ("LIGHTNING_HIGH_VOLTAGE_PER_BATCH", "LIGHTNING_EXTREME_HIGH_VOLTAGE_PER_BATCH",
                  "DISCHARGE_INJURY_CHANCE", "lightningHighVoltagePerBatch"):
        if token not in config:
            problems.append(f"config: missing {token}")
    for loc in ("en_us", "zh_cn"):
        ours = json.load(open(os.path.join(ASSET_DIR, "lang", loc + ".json"), encoding="utf-8"))
        for key in ("item." + NS + ".charged_green_crystal_matrix",
                    "item." + NS + ".lightning_self_supply_matrix",
                    "tooltip." + NS + ".charged_green_crystal_matrix",
                    "tooltip." + NS + ".charged_green_crystal_matrix.chance",
                    "tooltip." + NS + ".lightning_matrix.contents",
                    "tooltip." + NS + ".lightning_matrix.rate",
                    "tooltip." + NS + ".lightning_matrix.sink",
                    "advancement." + NS + ".energized_player.title",
                    "advancement." + NS + ".energized_player.description"):
            if key not in ours:
                problems.append(f"{loc}: lightning family asks for missing {key}")
    recipe = json.load(open(os.path.join(RES, "data", NS, "recipes",
                                         "lightning_self_supply_matrix.json"), encoding="utf-8"))
    wrapped = recipe.get("recipes", [{}])[0]
    conds = wrapped.get("conditions", [])
    if not any(c.get("modid") == "ae2lt" for c in conds if isinstance(c, dict)):
        problems.append("lightning_self_supply_matrix recipe: missing the forge:mod_loaded ae2lt gate")
    print("lightning family: charged lattice, self-supply budget and the ae2lt gate checked")


def check_aluminum_armor():
    """The aluminium/alloy armour sets ported from 1.21.1's d9f1c450d. 1.20.1 has no armour-material
    registry, so the material is an anonymous interface impl whose getName() feeds Forge's default
    getArmorTexture formatting - the layer PNGs must sit exactly at <modid>:textures/models/armor/.
    Mirrors upstream's AluminumArmorContractTest: figures, ingredients, textures, tags and lang."""
    armor = java_without_comments(open(os.path.join(JAVA_DIR, "items", "AluminumArmor.java"),
                                       encoding="utf-8").read())
    for token in ("ALUMINUM_DEFENSE", "ALUMINUM_ALLOY_DEFENSE", "durabilityMultiplier",
                  "ENCHANTMENT_VALUE = 14", "BASE_DURABILITY", "getDurabilityForType",
                  "c\", \"ingots/aluminum", "c\", \"ingots/aluminum_alloy",
                  "Prototype1201.MOD_ID + \":\" + spec.prefix()"):
        if token not in armor:
            problems.append(f"AluminumArmor: missing {token}")
    reg = java_without_comments(open(os.path.join(JAVA_DIR, "Registration.java"), encoding="utf-8").read())
    pieces = ("helmet", "chestplate", "leggings", "boots")
    for prefix in ("aluminum", "aluminum_alloy"):
        for piece in pieces:
            if f'ITEMS.register("{prefix}_{piece}"' not in reg:
                problems.append(f"Registration: missing {prefix}_{piece} registration")
        if f'"{prefix}_alloy"' in reg and prefix == "aluminum":
            problems.append("Registration: plain aluminum must not collide with the alloy ids")
    figures = {"aluminum": (2, 6, 5, 2, 15), "aluminum_alloy": (3, 7, 6, 3, 30)}
    model_dir = os.path.join(ASSET_DIR, "models", "item")
    tex_item = os.path.join(ASSET_DIR, "textures", "item")
    tex_armor = os.path.join(ASSET_DIR, "textures", "models", "armor")
    data = os.path.join(RES, "data")
    for prefix, (h, c, l, b, mult) in figures.items():
        source = {
            "helmet": h, "chestplate": c, "leggings": l, "boots": b,
        }
        if f"{mult}" not in armor:
            problems.append(f"AluminumArmor: {prefix} durability multiplier {mult} not stated")
        for piece in pieces:
            recipe = f"data/{NS}/recipes/{prefix}_{piece}.json"
            body = json.load(open(os.path.join(RES, recipe), encoding="utf-8")) if os.path.isfile(
                os.path.join(RES, recipe)) else None
            if body is None:
                problems.append(f"missing {recipe}")
                continue
            result = body.get("result", {})
            if result.get("item") != f"{NS}:{prefix}_{piece}":
                problems.append(f"{recipe}: wrong result id")
            if body.get("type") == "minecraft:crafting_shaped":
                if json.dumps(body).find("c:ingots/aluminum") < 0:
                    problems.append(f"{recipe}: shaping must use the aluminium ingot tag")
            elif body.get("type") == "minecraft:smithing_transform":
                if body.get("template", {}).get("item") != "neoecoae:aluminum_alloy_upgrade_smithing_template" \
                        or body.get("base", {}).get("item") != f"{NS}:aluminum_{piece}":
                    problems.append(f"{recipe}: wrong smithing template or base")
            else:
                problems.append(f"{recipe}: unexpected recipe type {body.get('type')}")
            for path in (os.path.join(model_dir, f"{prefix}_{piece}.json"),
                         os.path.join(tex_item, f"{prefix}_{piece}.png")):
                if not os.path.isfile(path):
                    problems.append(f"missing armour asset {path}")
        for layer in (1, 2):
            png = os.path.join(tex_armor, f"{prefix}_layer_{layer}.png")
            if not os.path.isfile(png):
                problems.append(f"missing armour layer sprite {png}")
    for slot, member in (("chest", "chestplate"), ("foot", "boots"), ("head", "helmet"), ("leg", "leggings")):
        tag = f"data/minecraft/tags/items/{slot}_armor.json"
        path = os.path.join(RES, tag)
        if not os.path.isfile(path):
            problems.append(f"missing {tag}")
        else:
            body = json.load(open(path, encoding="utf-8"))
            for prefix in ("aluminum", "aluminum_alloy"):
                if f"{NS}:{prefix}_{member}" not in body.get("values", []):
                    problems.append(f"{tag}: missing {prefix}_{member}")
    alloy = os.path.join(RES, "data/c/tags/items/ingots/aluminum_alloy.json")
    if not os.path.isfile(alloy) or "#forge:ingots/aluminum_alloy" not in open(alloy, encoding="utf-8").read():
        problems.append("c:ingots/aluminum_alloy must bridge to #forge:ingots/aluminum_alloy")
    for loc in ("zh_cn", "en_us"):
        lang = json.load(open(os.path.join(LANG_DIR, loc + ".json"), encoding="utf-8"))
        for prefix in ("aluminum", "aluminum_alloy"):
            for piece in pieces:
                key = f"item.{NS}.{prefix}_{piece}"
                if key not in lang:
                    problems.append(f"{loc}: missing armour name {key}")
    print("aluminum and aluminum-alloy armour sets: 8 items, 8 recipes, 4 tags, 12 sprites checked")


def check_pigmee_crossover():
    """The pigmeecraft crossover family ported from 1.21.1's 68404c7c5: the pigmee matrix joins AE2's
    native drive through two cell-handler bridges and three mixins, the portable matrix rides AE2's
    portable item cell, and the pigmee assembler is a Family.PIGMEE machine with no upgrade column."""
    items_dir = os.path.join(JAVA_DIR, "items")
    for name, tokens in (
        ("PigmeeStorageCellItem.java", ("INativeMEStorageRestrictedItem", "isNativeMEStorageRestricted",
                                        "PigmeePink.COLOR")),
        ("PigmeePortableStorageCellItem.java", ("BATTERY_AE = 2500.0", "StorageTier.SIZE_1K",
                                                "GOLDEN_CARROT", "PIGMEE_COLOR = 0xFF55FF")),
        ("PigmeeNativeDriveCellHandler.java", ("StorageCells.addCellHandler", "ECOStorageCells.getCellInventory")),
        ("PigmeePortableEcoCellHandler.java", ("ECOStorageCells.register", "new ECOStorageCell(stack, saveProvider)")),
        ("PigmeeDisassemblySound.java", ("PIG_DEATH", "0.5F, 1.2F")),
    ):
        path = os.path.join(items_dir, name)
        if not os.path.isfile(path):
            problems.append(f"missing items/{name}")
            continue
        body = java_without_comments(open(path, encoding="utf-8").read())
        for token in tokens:
            if token not in body:
                problems.append(f"items/{name}: missing {token}")
    pink = java_without_comments(open(os.path.join(JAVA_DIR, "tooltip", "PigmeePink.java"),
                                      encoding="utf-8").read())
    for token in ("ChatFormatting.LIGHT_PURPLE", 'List.of("\\u732a\\u54aa", "Pigmee")'):
        if token not in pink:
            problems.append(f"tooltip/PigmeePink: missing {token}")
    mixins_path = os.path.join(RES, "neoecoprototype1201.mixins.json")
    mixins = json.load(open(mixins_path, encoding="utf-8")).get("mixins", [])
    for name in ("PigmeeDisassemblySoundMixin", "PigmeePortableCellEcoInterfaceMixin",
                 "PigmeeStorageCellEcoBridgeMixin"):
        if name not in mixins:
            problems.append(f"mixins.json: missing {name}")
    be = java_without_comments(open(os.path.join(JAVA_DIR, "blockentity", "crafting",
                                                 "SimplifyStonecuttingAssemblerBlockEntity.java"),
                                    encoding="utf-8").read())
    for token in ("L1, EC9, PIGMEE", "PIGMEE_MAX_RUNS_PER_CYCLE = 1", "PIGMEE_CYCLE_TICKS = 30 * 20",
                  "UpgradeInventories.empty()", "public Family getFamily()"):
        if token not in be:
            problems.append(f"SimplifyStonecuttingAssemblerBlockEntity: missing {token}")
    screen = java_without_comments(open(os.path.join(JAVA_DIR, "client", "ProcessorAssemblerScreen.java"),
                                        encoding="utf-8").read())
    if "pigmee_processor_assembler.json" not in screen or "DEFAULT_STYLE" not in screen:
        problems.append("ProcessorAssemblerScreen: the pigmee pink style mapping is missing")
    reg = java_without_comments(open(os.path.join(JAVA_DIR, "Registration.java"), encoding="utf-8").read())
    for token in ("NAME_THEME_PIGMEE = 0xFFFF55FF", "isLoaded(\"pigmeecraft\")",
                  '"pigmee_portable_storage_cell"', "output.accept(PIGMEE_PORTABLE_STORAGE_CELL.get())"):
        if token not in reg:
            problems.append(f"Registration: missing {token}")
    # The gated recipes must be forge:conditional wrappers, not bare forge:conditions keys.
    for name in ("pigmee_portable_storage_cell", "pigmee_processor_assembler"):
        path = os.path.join(RES, "data", NS, "recipes", name + ".json")
        data = json.load(open(path, encoding="utf-8")) if os.path.isfile(path) else None
        if data is None:
            problems.append(f"missing recipes/{name}.json")
        elif data.get("type") != "forge:conditional":
            problems.append(f"recipes/{name}.json: gated ids must sit in a forge:conditional wrapper")
    # The portable matrix is deliberately undisassemblable on both lines.
    if NS + ":pigmee_portable_storage_cell" not in UNDISASSEMBLABLY:
        problems.append("pigmee_portable_storage_cell belongs in UNDISASSEMBLABLY (1.21.1 ships no table)")
    print("pigmee crossover: portable matrix, drive bridges, 3 mixins and the pink assembler checked")


def check_cross_tick_migration():
    """Ascension disks replace a formed host over 40 ticks through eco 20.5.11's
    ECOMultiblockReplacement session, so eco's own isMultiblockReplacementInProgress guards freeze
    host state and part appearance without any migration-freeze mixins on this line."""
    manager = os.path.join(JAVA_DIR, "items", "MigrationManager.java")
    if not os.path.isfile(manager):
        problems.append("missing items/MigrationManager.java")
        return
    text = java_without_comments(open(manager, encoding="utf-8").read())
    for token in ("DURATION_TICKS = 40", "ECOMultiblockReplacement.begin", "session.replace",
                  "session.close", "SavedData", "CHUNK_TICKET", "markDriveAppearanceDirty",
                  "matchTierUpTo", "removeContents(level, anchor)",
                  "removeContents(level, step.pos)"):
        if token not in text:
            problems.append(f"MigrationManager: missing {token}")
    card = java_without_comments(open(os.path.join(JAVA_DIR, "items",
                                                   "SimplifyStructureExpansionCardItem.java"),
                                      encoding="utf-8").read())
    for token in ("MigrationManager.start", "static final class Owed", "BackupDriveItem.wearTier",
                  "BackupDriveItem.oweShell", "movedBlockRefunds", "rescueContents", "takeOut",
                  "public static boolean hasCraftingWork(MultiBlockBuildController.Host host)",
                  "getRunningBatchCount()", "getLocalRunningThreadCount()", "getActiveCPUCount()",
                  "card.neoecoprototype1201.expansion.crafting_busy",
                  "Map<BlockPos, List<ItemStack>> contents = rescueContents(swap.moved(), level, pos, false);",
                  "ECOFluidInputHatchBlockEntity hatch"):
        if token not in card:
            problems.append(f"SimplifyStructureExpansionCardItem: missing {token}")
    # A formed host with a running crafting batch or active computation CPU must refuse the upgrade;
    # the refusal line is the 1.21.1 text verbatim in both languages.
    for loc in ("zh_cn", "en_us"):
        ours = json.load(open(os.path.join(LANG_DIR, loc + ".json"), encoding="utf-8"))
        ref = REF_LANG_SNIPPET[loc]
        key = "card." + NS + ".expansion.crafting_busy"
        if ours.get(key) != ref.get("card.neoecoprototype.expansion.crafting_busy"):
            problems.append(f"{loc}: {key} differs from 1.21.1")
    drive = java_without_comments(open(os.path.join(JAVA_DIR, "items",
                                                    "SimplifyMigrationDriveItem.java"),
                                       encoding="utf-8").read())
    for token in ("targetTierColor", "swapRewards"):
        if token not in drive:
            problems.append(f"SimplifyMigrationDriveItem: missing {token}")
    backup = java_without_comments(open(os.path.join(JAVA_DIR, "items", "BackupDriveItem.java"),
                                        encoding="utf-8").read())
    if "wearTier(ItemStack bag, int colour)" not in backup:
        problems.append("BackupDriveItem: missing wearTier")
    main = java_without_comments(open(os.path.join(JAVA_DIR, "Prototype1201.java"),
                                      encoding="utf-8").read())
    for token in ("MigrationManager.clearSessions", "MigrationManager.tick", "MigrationManager.discard"):
        if token not in main:
            problems.append(f"Prototype1201: missing {token}")
    mixins = json.load(open(os.path.join(RES, "neoecoprototype1201.mixins.json"), encoding="utf-8"))
    for name in mixins.get("mixins", []):
        if "Migration" in name:
            problems.append(f"migration freeze mixin {name} should not be needed with eco 20.5.11")
    print("cross-tick migration wave, eco replacement session and Owed bag checked")


def check_screen_styles():
    """AEBaseScreen.<init> calls WidgetContainer.add("verticalToolbar", ...) unconditionally,
    which throws IllegalStateException when the style lacks that widget. AE2's own styles inherit
    it from common/common.json; ours are self-contained and must declare it. Forge swallows the
    exception in PlayMessages$OpenContainer, so a missing entry shows up only as a dead GUI."""
    folder = os.path.join(ASSET_DIR, "screens")
    count = 0
    for name in sorted(os.listdir(folder)):
        if not name.endswith(".json"):
            continue
        count += 1
        style = json.load(open(os.path.join(folder, name), encoding="utf-8"))
        if "includes" not in style and "verticalToolbar" not in style.get("widgets", {}):
            problems.append(f"screens/{name}: self-contained AEBaseScreen style missing "
                            "widgets.verticalToolbar")
    print(f"screen styles: {count} checked for AEBaseScreen's required verticalToolbar")


def check_three_families():
    """The workstation card, the two ME chests, and the comet/dissociator ecosystem."""
    ROOT = os.path.dirname(os.path.dirname(os.path.dirname(RES)))
    ASSETS = ASSET_DIR
    DATA = os.path.join(RES, "data", NS)

    def j(path):
        p = os.path.join(ROOT, path)
        if not os.path.isfile(p):
            problems.append(f"missing {path}")
            return None
        try:
            return json.load(open(p, encoding="utf-8"))
        except Exception as exc:
            problems.append(f"unparseable {path}: {exc}")
            return None

    # 1. Workstation card: eco's two public doors plus our own card and its IWS recipe.
    support = os.path.join(JAVA_DIR, "registration", "ProcessorAssemblyWorkstationSupport.java")
    if not os.path.isfile(support):
        problems.append("missing ProcessorAssemblyWorkstationSupport.java")
    else:
        text = open(support, encoding="utf-8").read()
        for token in ("ECOWorkstationModules.register", "ECOWorkstationRecipeAdapters.register",
                      "RECIPE_SCALE = 64",
                      "ICON_TEXTURE, CIRCUIT_TEXTURE, IDLE_MODEL, WORKING_MODEL"):
            if token not in text:
                problems.append(f"ProcessorAssemblyWorkstationSupport: missing {token}")
    proto = open(os.path.join(JAVA_DIR, "Prototype1201.java"), encoding="utf-8").read()
    if "ProcessorAssemblyWorkstationSupport.register()" not in proto:
        problems.append("commonSetup never calls ProcessorAssemblyWorkstationSupport.register()")
    card = j("src/main/resources/data/neoecoprototype1201/recipes/"
             "large_integrated_working_station/processor_assembly_workstation_card.json")
    if card and (card.get("type") != "neoecoae:large_integrated_working_station"
                 or card.get("energy") != 10000
                 or card.get("itemOutput", {}).get("item") != NS + ":processor_assembly_workstation_card"):
        problems.append("processor_assembly_workstation_card recipe drifted from 1.21.1")
    for tex in ("textures/item/processor_assembly_workstation_card.png",
                "textures/gui/workstation/processor_assembly_icon.png",
                "textures/gui/workstation/processor_assembly_circuit.png"):
        if not os.path.isfile(os.path.join(ASSETS, tex)):
            problems.append(f"workstation card texture missing: {tex}")

    # 1b. Workstation visual contract: eco's palette source, our colormap, formed models and guide preview.
    atlas = j("src/main/resources/assets/minecraft/atlases/blocks.json")
    palette = None
    if atlas:
        for source in atlas.get("sources", []):
            if source.get("type") == "neoecoae:workstation_palette":
                palette = source.get("palettes", {})
                break
    if not palette:
        problems.append("blocks.json lacks neoecoae:workstation_palette (eco's own palettes would be lost)")
    else:
        for key in ("normal", "advanced_ae", NS + ":l1"):
            if key not in palette:
                problems.append(f"blocks.json workstation palette missing {key}")
        cmap = palette.get(NS + ":l1")
        if cmap and cmap.startswith(NS + ":"):
            rel = cmap.split(":", 1)[1]
            if not os.path.isfile(os.path.join(ASSETS, "textures", rel + ".png")):
                problems.append(f"missing workstation colormap texture {cmap}")
    for model in ("controller_off.json", "controller_on.json", "controller_off_smart.json",
                  "controller_on_smart.json", "preview_empty.json"):
        p = os.path.join(ASSETS, "models", "block", "workstation", model)
        if not os.path.isfile(p):
            problems.append(f"missing workstation model {model}")
            continue
        try:
            data = json.load(open(p, encoding="utf-8"))
        except Exception as exc:
            problems.append(f"unparseable workstation model {model}: {exc}")
            continue
        for tex in data.get("textures", {}).values():
            if tex.startswith(NS + ":block/working_station/controller_formed/colored/"):
                continue
            if not tex.startswith("neoecoae:block/working_station/"):
                problems.append(f"workstation model {model} references unexpected texture {tex}")
    preview = j("src/main/resources/assets/neoecoprototype1201/blockstates/workstation_preview.json")
    if preview:
        for variant in ("body=true", "body=false"):
            m = preview.get("variants", {}).get(variant, {}).get("model", "")
            if not m.startswith(NS + ":block/workstation/"):
                problems.append(f"workstation_preview {variant} points to unexpected model {m}")

    # 2. ME chests: both tiers, their shared BE, menu, screen and recipes.
    chest_be = open(os.path.join(JAVA_DIR, "blockentity", "storage",
                                 "EnergizedMEChestBlockEntity.java"), encoding="utf-8").read()
    for token in ("IECOConfigurableCellDrive", "EC1_MAX_POWER = 200_000.0",
                  "ENERGIZED_MAX_POWER = 20_000_000.0", "ECOStorageCells.getCellInventory"):
        if token not in chest_be:
            problems.append(f"EnergizedMEChestBlockEntity: missing {token}")
    for name in ("ec1_me_chest", "energized_me_chest"):
        bs = j(f"src/main/resources/assets/{NS}/blockstates/{name}.json")
        if bs and ("facing" not in json.dumps(bs) or "cell_state" not in json.dumps(bs)):
            problems.append(f"blockstates/{name}.json: expected facing and cell_state multipart variants")
        recipe = j(f"src/main/resources/data/{NS}/recipes/{name}.json")
        if recipe and recipe.get("result", {}).get("item") != NS + ":" + name:
            problems.append(f"recipes/{name}.json: wrong shaped result")
        if not os.path.isfile(os.path.join(DATA, "loot_tables", "blocks", name + ".json")):
            problems.append(f"loot_tables/blocks/{name}.json missing")
    # 1.21.1's 891e04de4: body_east's inner west face must bind the opaque drive_inside slot, never the
    # cutout details layer - a cutout inner wall plus the culled down face shows the floor through the slot.
    chest_base = j(f"src/main/resources/assets/{NS}/models/block/energized_me_chest_base.json")
    if chest_base:
        for element in chest_base.get("elements", []):
            if element.get("name") == "body_east":
                west = element.get("faces", {}).get("west", {}).get("texture")
                if west != "#4":
                    problems.append("energized_me_chest_base body_east west must bind opaque #4, not #details")

    # 3. Comet ecosystem: structure, cold field, core, dissociator and its recipe type.
    config = open(os.path.join(JAVA_DIR, "config", "NeoECOPrototypeServerConfig.java"),
                  encoding="utf-8").read()
    for token in ("CRYOTHEUM_METEORITE_ENABLED_DEFAULT = true", "METEORITE_COLD_FIELD_ENABLED",
                  "METEORITE_FREEZE_RADIUS_DEFAULT = 3", "METEORITE_ICE_RADIUS_DEFAULT = 6"):
        if token not in config:
            problems.append(f"NeoECOPrototypeServerConfig: missing {token}")
    if "MeteoriteColdField::onPlayerTick" not in proto:
        problems.append("MeteoriteColdField is not wired to the Forge tick bus")
    structure = j(f"src/main/resources/data/{NS}/worldgen/structure/cryotheum_meteorite.json")
    if structure and (structure.get("type") != NS + ":cryotheum_meteorite"
                      or structure.get("radius") != 10 or structure.get("center_y") != 140):
        problems.append("worldgen/structure/cryotheum_meteorite.json: wrong type or geometry")
    set_ok = j(f"src/main/resources/data/{NS}/worldgen/structure_set/cryotheum_meteorite.json")
    if set_ok and set_ok.get("structures", [{}])[0].get("structure") != NS + ":cryotheum_meteorite":
        problems.append("worldgen/structure_set/cryotheum_meteorite.json: wrong structure id")
    sighting = j(f"src/main/resources/data/{NS}/advancements/meteorite_sighting.json")
    if not sighting:
        # The award code in MeteoriteColdField silently no-ops when this file is absent, so a
        # missing JSON must fail loudly instead of hiding behind the old `if sighting` guard.
        problems.append("advancements/meteorite_sighting.json missing (寒星掠影 award would no-op)")
    elif sighting.get("display", {}).get("icon", {}).get("item") != NS + ":meteorite_core":
        problems.append("advancements/meteorite_sighting.json: 1.20.1 expects display.icon.item")
    dissociation = j(f"src/main/resources/data/{NS}/recipes/dissociation/meteorite_core.json")
    if dissociation and (dissociation.get("type") != NS + ":dissociation"
                         or len(dissociation.get("products", {})) != 12
                         or dissociation.get("draws") != 12):
        problems.append("recipes/dissociation/meteorite_core.json drifted from 1.21.1")
    for name in ("meteorite_core", "meteorite_dissociator"):
        if not os.path.isfile(os.path.join(DATA, "loot_tables", "blocks", name + ".json")):
            problems.append(f"loot_tables/blocks/{name}.json missing")
        if f'"{NS}:{name}"' not in open(os.path.join(ROOT, "src/main/resources/data/minecraft/tags/blocks/"
                                                   "mineable/pickaxe.json"), encoding="utf-8").read():
            problems.append(f"mineable/pickaxe tag missing {NS}:{name}")
    print("three families: workstation card, 2 ME chests, comet/dissociator checked")


def main():
    if not os.path.isdir(ADV_DIR):
        print(f"no advancements at {ADV_DIR}")
        return 1
    check_pages()
    check_recipes()
    check_material_tags()
    check_l1_energy_cell()
    check_ecop_crafting_units()
    check_small_parity()
    check_recipe_parity()
    check_assembler_hand_feed()
    check_data_ids()
    check_models()
    check_texture_frames()
    check_block_tags()
    check_blockstates()
    check_grette()
    check_cold_content()
    check_jade_keys()
    check_slot_count()
    check_runtime_wiring()
    check_type_fee_parity()
    check_eco_baseline()
    check_all_items_fluid_keys()
    check_emi_integration()
    check_optional_upgrade_mixins()
    check_optional_integration_isolation()
    check_three_families()
    check_assembler_progress_and_speed()
    check_derived_processor_recipes()
    check_singularity_tooltip()
    check_tooltip_handler()
    check_cross_tick_migration()
    check_aluminum_armor()
    check_wireless_link()
    check_lightning_family()
    check_pigmee_crossover()
    check_screen_styles()
    nodes = sorted(f for f in os.listdir(ADV_DIR) if f.endswith(".json"))
    for name in nodes:
        check_node(name[:-5], json.load(open(os.path.join(ADV_DIR, name), encoding="utf-8")))
    for name in sorted(os.listdir(TAG_DIR)):
        tag = json.load(open(os.path.join(TAG_DIR, name), encoding="utf-8"))
        for entry in tag.get("values", []):
            member, required = entry["id"], entry.get("required", True)
            if not member.startswith(NS + ":"):
                continue
            if member not in OURS:
                problems.append(f"tags/{name}: member {member} has no name on this line")
            elif required and is_gated(member):
                problems.append(f"tags/{name}: {member} is registered only with an optional mod,"
                                " so a required entry is a load error on a pack without it")
            elif not required and not is_gated(member):
                problems.append(f"tags/{name}: optional member {member} is unconditional here"
                                " - an optional miss is silent, make it required or drop it")
    print(f"advancements: {len(nodes)} nodes, {len(OURS)} registered ids, "
          f"{len(PROVEN)} recipe-proven ids")
    for problem in problems:
        print("  FAIL " + problem)
    if not problems:
        print("  all references resolve")
    return 1 if problems else 0


sys.exit(main())
