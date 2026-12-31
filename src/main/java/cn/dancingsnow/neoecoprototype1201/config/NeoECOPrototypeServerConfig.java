package cn.dancingsnow.neoecoprototype1201.config;

import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.common.ForgeConfigSpec;

import java.util.List;

/** Server settings for production, machine tiers and self-growing cells. */
public final class NeoECOPrototypeServerConfig {
    public static final ForgeConfigSpec SPEC;
    public static final ForgeConfigSpec.IntValue CRYOTHEUM_ORE_FREEZE_TICKS;
    public static final ForgeConfigSpec.ConfigValue<List<? extends String>> CRYOTHEUM_ORE_DIMENSIONS;
    public static final ForgeConfigSpec.BooleanValue CRYOTHEUM_METEORITE_ENABLED;
    public static final ForgeConfigSpec.BooleanValue METEORITE_COLD_FIELD_ENABLED;
    public static final ForgeConfigSpec.IntValue METEORITE_FREEZE_RADIUS;
    public static final ForgeConfigSpec.IntValue METEORITE_ICE_RADIUS;
    public static final int METEORITE_FREEZE_RADIUS_DEFAULT = 3;
    public static final int METEORITE_ICE_RADIUS_DEFAULT = 6;
    public static final boolean CRYOTHEUM_METEORITE_ENABLED_DEFAULT = true;
    public static final ForgeConfigSpec.BooleanValue DERIVE_PROCESSOR_RECIPES_FROM_INSCRIBER;
    public static final ForgeConfigSpec.ConfigValue<List<? extends String>> DISABLED_PROCESSOR_RECIPES;
    public static final ForgeConfigSpec.IntValue PROCESSOR_ASSEMBLER_MAX_RUNS_PER_CYCLE;
    public static final int PROCESSOR_ASSEMBLER_MAX_RUNS_PER_CYCLE_DEFAULT = 64;
    public static final int PROCESSOR_ASSEMBLER_MAX_RUNS_PER_CYCLE_LIMIT = 192;
    public static final boolean MIGRATION_DRIVE_REFUND_BLOCKS_DEFAULT = false;
    public static final ForgeConfigSpec.BooleanValue MIGRATION_DRIVE_REFUND_BLOCKS;
    public static final ForgeConfigSpec.LongValue SINGULARITY_CELL_TICKS_PER_BATCH;
    public static final ForgeConfigSpec.LongValue SINGULARITY_CELL_AMOUNT_PER_BATCH;
    public static final ForgeConfigSpec.LongValue SKY_STONE_DUST_CELL_TICKS_PER_BATCH;
    public static final ForgeConfigSpec.LongValue SKY_STONE_DUST_CELL_AMOUNT_PER_BATCH;
    public static final ForgeConfigSpec.LongValue SOURCE_CELL_TICKS_PER_BATCH;
    public static final ForgeConfigSpec.LongValue SOURCE_CELL_AMOUNT_PER_BATCH;
    public static final long CELL_TICKS_PER_BATCH_MIN = 60L;
    public static final long CELL_TICKS_PER_BATCH_MAX = 1L << 24;
    public static final long CELL_AMOUNT_PER_BATCH_MAX = Long.MAX_VALUE;

    public static final boolean WIRELESS_LINKS_DEFAULT = true;
    public static final ForgeConfigSpec.BooleanValue WIRELESS_LINKS;
    public static final ForgeConfigSpec.IntValue WIRELESS_MAX_LINKS_PER_DEVICE;
    public static final ForgeConfigSpec.IntValue WIRELESS_MAX_RANGE_BLOCKS;
    public static final ForgeConfigSpec.BooleanValue WIRELESS_ALLOW_CROSS_DIMENSION;
    public static final ForgeConfigSpec.DoubleValue WIRELESS_AE_PER_LINK_PER_TICK;

    public static final ForgeConfigSpec.LongValue LIGHTNING_HIGH_VOLTAGE_PER_BATCH;
    public static final ForgeConfigSpec.LongValue LIGHTNING_EXTREME_HIGH_VOLTAGE_PER_BATCH;
    public static final int DISCHARGE_INJURY_CHANCE_DEFAULT = 8;
    public static final ForgeConfigSpec.IntValue DISCHARGE_INJURY_CHANCE;

    static {
        var builder = new ForgeConfigSpec.Builder();
        builder.push("cryotheum_ore");
        CRYOTHEUM_ORE_DIMENSIONS = builder
                .comment("Reserved for the later worldgen batch; currently does not generate ores.",
                        "Dimensions by full ID. Default: [] (all off).",
                        "为后续世界生成移植预留；当前不会生成矿石。默认 []（全部关闭）。")
                .defineListAllowEmpty(List.of("dimensions"), List::of,
                        value -> value instanceof String id && ResourceLocation.tryParse(id) != null);
        CRYOTHEUM_ORE_FREEZE_TICKS = builder
                .comment("Freeze ticks per broken cryotheum ore. Default: 60; range: 0..600; 0 disables it.",
                        "每挖掉一块天外寒冰矿获得的冰冻刻数。默认 60，范围 0..600，0 为关闭。")
                .defineInRange("freeze_ticks", 60, 0, 600);
        builder.pop();
        builder.push("cryotheum_meteorite");
        CRYOTHEUM_METEORITE_ENABLED = builder
                .comment("Whether the floating End comet generates. Read while chunks generate, so placed comets stay.",
                        "末地漂浮陨石是否生成。在区块生成时决定，关闭不影响已生成的陨石。")
                .define("enabled", CRYOTHEUM_METEORITE_ENABLED_DEFAULT);
        METEORITE_COLD_FIELD_ENABLED = builder
                .comment("Whether the meteorite core chills players and freezes nearby water.",
                        "末地陨石核心是否向外散发极寒：靠近直接冻伤，附近的水结冰。")
                .define("cold_field_enabled", true);
        METEORITE_FREEZE_RADIUS = builder
                .comment("Radius in blocks around a meteorite core where a player freezes outright, 0 = off.",
                        "陨石核心周围直接冻伤的半径（格），0 = 关闭。")
                .defineInRange("freeze_radius", METEORITE_FREEZE_RADIUS_DEFAULT, 0, 8);
        METEORITE_ICE_RADIUS = builder
                .comment("Radius in blocks around a meteorite core where water freezes to blue or packed ice, 0 = off.",
                        "陨石核心周围水结冰的半径（格），0 = 关闭。")
                .defineInRange("ice_radius", METEORITE_ICE_RADIUS_DEFAULT, 0, 12);
        builder.pop();
        builder.push("processor_assembler");
        DERIVE_PROCESSOR_RECIPES_FROM_INSCRIBER = builder
                .comment("Whether the processor assembler accepts recipes derived from AE2 inscriber recipes. Default: true.",
                        "Changes apply after restarting the server.",
                        "处理器装配室是否接受从 AE2 压印器配方推导的配方。默认 true。",
                        "改动后请重启服务端生效。")
                .define("derive_processor_recipes_from_inscriber", true);
        DISABLED_PROCESSOR_RECIPES = builder
                .comment("Processor output IDs disabled in both declared and inscriber-derived recipes. Default: [].",
                        "Example: [\"ae2:logic_processor\"]. Changes apply after restarting the server.",
                        "同时禁用声明配方与压印器推导配方的产物 ID。默认 []。",
                        "示例：[\"ae2:logic_processor\"]。改动后请重启服务端生效。")
                .defineListAllowEmpty("disabled_processor_recipes", List::of,
                        value -> value instanceof String id && ResourceLocation.tryParse(id) != null);
        PROCESSOR_ASSEMBLER_MAX_RUNS_PER_CYCLE = builder
                .comment("Maximum runs per EC9 cycle. Default: 64; range: 1..192.",
                        "The basic L1 assembler always runs exactly one recipe unit.",
                        "EC9 单周期最大配方份数。默认 64，范围 1..192。",
                        "基础 L1 装配室每次固定执行一份。")
                .defineInRange("processor_assembler_max_runs_per_cycle",
                        PROCESSOR_ASSEMBLER_MAX_RUNS_PER_CYCLE_DEFAULT, 1,
                        PROCESSOR_ASSEMBLER_MAX_RUNS_PER_CYCLE_LIMIT);
        builder.pop();
        builder.push("singularity_cell");
        SINGULARITY_CELL_TICKS_PER_BATCH = builder
                .comment("Ticks per batch. Default: 600 | Range: 60~16777216.",
                        "奇点单元产出间隔（刻）。默认 600 | 范围 60~16777216。")
                .defineInRange("ticks_per_batch", 600L, CELL_TICKS_PER_BATCH_MIN, CELL_TICKS_PER_BATCH_MAX);
        SINGULARITY_CELL_AMOUNT_PER_BATCH = builder
                .comment("Singularities per batch. Default: 120 | Range: 1~Long.MAX.",
                        "每批产出的奇点数量。默认 120 | 范围 1~Long.MAX。")
                .defineInRange("amount_per_batch", 120L, 1L, CELL_AMOUNT_PER_BATCH_MAX);
        builder.pop();
        builder.push("sky_stone_dust_cell");
        SKY_STONE_DUST_CELL_TICKS_PER_BATCH = builder
                .comment("Ticks per batch for the meteorite-dust cell. Default: 600 | Range: 60~16777216.",
                        "Note: independent from the singularity cell.",
                        "陨石粉单元产出间隔（刻）。默认 600 | 范围 60~16777216。",
                        "注：与奇点单元配置相互独立。")
                .defineInRange("ticks_per_batch", 600L, CELL_TICKS_PER_BATCH_MIN, CELL_TICKS_PER_BATCH_MAX);
        SKY_STONE_DUST_CELL_AMOUNT_PER_BATCH = builder
                .comment("Dust per batch. Default: 120 | Range: 1~Long.MAX.",
                        "每批产出的陨石粉数量。默认 120 | 范围 1~Long.MAX。")
                .defineInRange("amount_per_batch", 120L, 1L, CELL_AMOUNT_PER_BATCH_MAX);
        builder.pop();
        builder.push("source_cell");
        SOURCE_CELL_TICKS_PER_BATCH = builder
                .comment("Ticks per batch for the source cell. Default: 600 | Range: 60~16777216.",
                        "Note: independent from the singularity and meteorite-dust cells.",
                        "魔源单元产出间隔（刻）。默认 600 | 范围 60~16777216。",
                        "注：与奇点单元、陨石粉单元的配置相互独立。")
                .defineInRange("ticks_per_batch", 600L, CELL_TICKS_PER_BATCH_MIN, CELL_TICKS_PER_BATCH_MAX);
        SOURCE_CELL_AMOUNT_PER_BATCH = builder
                .comment("Source per batch. Default: 120 | Range: 1~Long.MAX.",
                        "每批产出的魔源数量。默认 120 | 范围 1~Long.MAX。")
                .defineInRange("amount_per_batch", 120L, 1L, CELL_AMOUNT_PER_BATCH_MAX);
        builder.pop();
        builder.push("migration_drive");
        MIGRATION_DRIVE_REFUND_BLOCKS = builder
                .comment("Whether a drive returns the blocks it replaces. Default: false.",
                        "Note: a mounted cell and stored patterns are preserved regardless of this switch.",
                        "升格迁移驱动是否返还换下的旧方块。默认 false。",
                        "注：机器内部的存储矩阵与样板无论开关均会保留。")
                .define("refund_replaced_blocks", MIGRATION_DRIVE_REFUND_BLOCKS_DEFAULT);
        builder.pop();
        builder.push("wireless_links");
        WIRELESS_LINKS = builder
                .comment("Master switch for wireless ME links (the card, rebuild and wake).",
                        "Off only disables the links; recorded links stay in the save.",
                        "无线 ME 链路系统总开关（含链路卡、重建与唤醒）。",
                        "关闭仅停用功能，已记录的链路数据仍保留在存档中。")
                .define("wireless_links", WIRELESS_LINKS_DEFAULT);
        WIRELESS_MAX_LINKS_PER_DEVICE = builder
                .comment("Extra ceiling on wireless edges per device. 0 = leave it to AE2.",
                        "A link is refused when the landing square has no channels left, or when joining"
                                + " two controllerless networks would take both to zero channels.",
                        "单台设备无线链路数的额外天花板。0 = 交回 AE2。",
                        "落点频道耗尽，或合并两张无控制器网会把两边都压成 0 频道时，链路被拒绝。")
                .defineInRange("wireless_max_links_per_device", 0, 0, 32);
        WIRELESS_MAX_RANGE_BLOCKS = builder
                .comment("Max distance between two devices, in blocks. 0 = default, 100000 = no limit.",
                        "Applied on bind; lowering it will not break existing links.",
                        "建立连接的最大距离（格）。0 = 默认，100000 = 不限。",
                        "仅对新建链路生效，调小不会断开已有链路。")
                .defineInRange("wireless_max_range_blocks", 50, 0, 100000);
        WIRELESS_ALLOW_CROSS_DIMENSION = builder
                .comment("Whether links may join devices in different dimensions.",
                        "Links already joined across dimensions stay until a player unbinds them.",
                        "是否允许跨维度建立无线链路。",
                        "已跨维度连上的链路不受开关影响，会保留到玩家主动解除。")
                .define("wireless_allow_cross_dimension", false);
        WIRELESS_AE_PER_LINK_PER_TICK = builder
                .comment("AE/t one live link draws from the network at its own end. 0 = free.",
                        "Charged live; a network that cannot pay keeps its links but stalls.",
                        "每条在线链路每刻消耗的网络 AE。0 = 免费。",
                        "每次扫描实时扣费；付不起的网络链路保留，但会停机。")
                .defineInRange("wireless_ae_per_link_per_tick", 50.0D, 0.0D, 16384.0D);
        builder.pop();
        builder.push("lightning_matrix");
        LIGHTNING_HIGH_VOLTAGE_PER_BATCH = builder
                .comment("High-voltage lightning added to the self-supply matrix per refill.",
                        "每次补充进闪电自产矩阵的高压闪电数量。")
                .defineInRange("high_voltage_per_batch", 120L, 1L, CELL_AMOUNT_PER_BATCH_MAX);
        LIGHTNING_EXTREME_HIGH_VOLTAGE_PER_BATCH = builder
                .comment("Extreme-high-voltage lightning added per refill. Much rarer than high voltage.",
                        "每次补充进闪电自产矩阵的超高压闪电数量，远比高压稀有。")
                .defineInRange("extreme_high_voltage_per_batch", 4L, 1L, CELL_AMOUNT_PER_BATCH_MAX);
        builder.pop();
        builder.push("charged_green_crystal_matrix");
        DISCHARGE_INJURY_CHANCE = builder
                .comment("How a charged lattice's discharge hurts, in tenths: 0 always summons a bolt,",
                        "10 always hurts directly, anything between rolls per discharge.",
                        "充能绿晶晶格放电的伤害方式（十分比）：0 = 必定召唤雷电，",
                        "10 = 必定直接扣血，中间值按次掷骰。")
                .defineInRange("discharge_injury_chance", DISCHARGE_INJURY_CHANCE_DEFAULT, 0, 10);
        builder.pop();
        SPEC = builder.build();
    }

    private NeoECOPrototypeServerConfig() {
    }

    public static <T> T current(ForgeConfigSpec.ConfigValue<T> value) {
        return SPEC.isLoaded() ? value.get() : value.getDefault();
    }

    public static long singularityCellTicksPerBatch() {
        return Math.max(CELL_TICKS_PER_BATCH_MIN, current(SINGULARITY_CELL_TICKS_PER_BATCH));
    }

    public static long singularityCellAmountPerBatch() {
        return Math.max(1L, Math.min(CELL_AMOUNT_PER_BATCH_MAX, current(SINGULARITY_CELL_AMOUNT_PER_BATCH)));
    }

    public static long skyStoneDustCellTicksPerBatch() {
        return Math.max(CELL_TICKS_PER_BATCH_MIN, current(SKY_STONE_DUST_CELL_TICKS_PER_BATCH));
    }

    public static long skyStoneDustCellAmountPerBatch() {
        return Math.max(1L, Math.min(CELL_AMOUNT_PER_BATCH_MAX, current(SKY_STONE_DUST_CELL_AMOUNT_PER_BATCH)));
    }

    public static long sourceCellTicksPerBatch() {
        return Math.max(CELL_TICKS_PER_BATCH_MIN, current(SOURCE_CELL_TICKS_PER_BATCH));
    }

    public static long sourceCellAmountPerBatch() {
        return Math.max(1L, Math.min(CELL_AMOUNT_PER_BATCH_MAX, current(SOURCE_CELL_AMOUNT_PER_BATCH)));
    }

    public static int processorAssemblerMaxRunsPerCycle() {
        return PROCESSOR_ASSEMBLER_MAX_RUNS_PER_CYCLE.get();
    }

    public static boolean isProcessorRecipeDisabled(net.minecraft.world.item.Item output) {
        ResourceLocation id = net.minecraftforge.registries.ForgeRegistries.ITEMS.getKey(output);
        return id != null && DISABLED_PROCESSOR_RECIPES.get().contains(id.toString());
    }

    /** High-voltage batch, floored at one and live-read like the other matrices. */
    public static long lightningHighVoltagePerBatch() {
        return Math.min(CELL_AMOUNT_PER_BATCH_MAX,
                Math.max(1L, LIGHTNING_HIGH_VOLTAGE_PER_BATCH.get()));
    }

    /** Extreme-high-voltage batch, independently tunable from the high-voltage one. */
    public static long lightningExtremeHighVoltagePerBatch() {
        return Math.min(CELL_AMOUNT_PER_BATCH_MAX,
                Math.max(1L, LIGHTNING_EXTREME_HIGH_VOLTAGE_PER_BATCH.get()));
    }

    /** Injury chance in tenths, clamped so a hand-edited file cannot go outside 0..10. */
    public static int dischargeInjuryChance() {
        return Math.max(0, Math.min(10, DISCHARGE_INJURY_CHANCE.get()));
    }
}
