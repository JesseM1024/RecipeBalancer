package com.jessetech.recipebalancer.mc.config;

import net.minecraftforge.common.ForgeConfigSpec;

/**
 * 流程图配置（Forge {@code ForgeConfigSpec}，文件 {@code config/recipebalancer-client.toml}）。
 *
 * <p>1.18.2 没有 NeoForge 自带的配置编辑界面（{@code ConfigurationScreen} 为 20.4+ 引入），
 * 配置只能直接改 TOML 文件；每个字段都写了中英文注释。
 */
public final class GraphLayoutConfig {

    public static final ForgeConfigSpec SPEC;

    /** JEI 导入时是否把源配方耗时预填到耗时格（总开关）。 */
    public static final ForgeConfigSpec.BooleanValue PREFILL_RECIPE_TIME;
    /** 是否允许按方法名/字段名反射猜测没有专门适配的模组耗时（默认开启）。 */
    public static final ForgeConfigSpec.BooleanValue PREFILL_RECIPE_TIME_REFLECTION;
    /** 配方对象上没有时间时，是否运行时实例化机器实体读取基础耗时（默认开启）。 */
    public static final ForgeConfigSpec.BooleanValue PREFILL_MACHINE_BASE_TIME;

    public static final ForgeConfigSpec.DoubleValue NODE_GAP;
    public static final ForgeConfigSpec.DoubleValue EDGE_LENGTH;
    public static final ForgeConfigSpec.DoubleValue FORCE_IDEAL;
    public static final ForgeConfigSpec.DoubleValue MIN_EDGE_LENGTH;
    public static final ForgeConfigSpec.DoubleValue EDGE_SATURATION;
    public static final ForgeConfigSpec.DoubleValue EDGE_OPACITY;
    public static final ForgeConfigSpec.DoubleValue DIM_OPACITY;
    public static final ForgeConfigSpec.DoubleValue ZOOM_MIN;
    public static final ForgeConfigSpec.DoubleValue ZOOM_MAX;
    /** 求解结果展示取整的黏附阈值（与整数距离不超过该值即显示为整数）。 */
    public static final ForgeConfigSpec.DoubleValue VALUE_SNAP_TOLERANCE;

    static {
        ForgeConfigSpec.Builder builder = new ForgeConfigSpec.Builder();
        NODE_GAP = builder
                .comment("同列相邻节点之间的额外行距（像素，分层布局用）。调大更松散。",
                        "Extra vertical gap between nodes of the same column, in pixels (layered layout).")
                .defineInRange("nodeGap", 32.0, 0.0, 200.0);
        EDGE_LENGTH = builder
                .comment("列与列之间的距离基准（像素）。调大列更分散，连线更长。",
                        "Base distance between columns, in pixels. Larger spreads the graph out.")
                .defineInRange("edgeLength", 128.0, 20.0, 400.0);
        FORCE_IDEAL = builder
                .comment("弹性布局的理想边长系数（相对 edgeLength）。调小节点更紧凑，调大更松散。",
                        "Ideal edge length factor for the force layout (relative to edgeLength).")
                .defineInRange("forceIdeal", 0.3, 0.15, 1.5);
        MIN_EDGE_LENGTH = builder
                .comment("弹性布局中相连节点的最小中心距（像素）。太小会让两个节点贴在一起、箭头看不见。",
                        "Minimum center distance between connected nodes in the force layout (px).")
                .defineInRange("minEdgeLength", 96.0, 16.0, 200.0);
        EDGE_SATURATION = builder
                .comment("连线向灰色混合的强度：0 = 保持物质本色，1 = 完全灰。",
                        "How much edge colors are desaturated: 0 = full color, 1 = gray.")
                .defineInRange("edgeSaturation", 0.5, 0.0, 1.0);
        EDGE_OPACITY = builder
                .comment("普通连线的基础不透明度（0.1-1）。总线主干与入靶段按比例同步变淡。",
                        "Base opacity of normal edges (0.1-1). Bus trunks and tips scale with it.")
                .defineInRange("edgeOpacity", 1.0, 0.1, 1.0);
        DIM_OPACITY = builder
                .comment("高亮某个节点时，其余连线被压低到的不透明度（0-1）。",
                        "Opacity applied to unrelated edges while a node is highlighted.")
                .defineInRange("dimOpacity", 0.1, 0.0, 1.0);
        ZOOM_MIN = builder
                .comment("流程图缩放下限（0.05-1）。自动适配视野与滚轮缩放都不低于它。",
                        "Minimum zoom of the graph view.")
                .defineInRange("zoomMin", 0.1, 0.05, 1.0);
        ZOOM_MAX = builder
                .comment("流程图缩放上限（0.5-6）。自动适配视野与滚轮缩放都不超过它。",
                        "Maximum zoom of the graph view.")
                .defineInRange("zoomMax", 3.0, 0.5, 6.0);
        VALUE_SNAP_TOLERANCE = builder
                .comment("求解结果文本/流程图启用「取整」时，数值与最近整数的距离不超过该阈值就黏附到整数，",
                        "用于消除 LP double 运算带来的浮点误差（如 2.0000000000000004 → 2）。",
                        "Value snapping tolerance for the solve result text/graph when rounding is enabled;",
                        "snaps values within this distance of an integer to eliminate LP double noise.")
                .defineInRange("valueSnapTolerance", 1.0E-10, 0.0, 0.49);

        builder.comment("JEI 导入行为。",
                        "JEI import behaviour.")
                .push("jei");
        PREFILL_RECIPE_TIME = builder
                .comment("从 JEI 写样板时，把源配方的耗时预填到耗时格（可随后手动修改）。",
                        "Pre-fill the encoding time slot with the source recipe's duration when importing from JEI.",
                        "推断失败时保持默认 1t，不会阻塞导入。",
                        "Falls back to 1t when the duration cannot be inferred.")
                .define("prefillRecipeTime", true);
        PREFILL_RECIPE_TIME_REFLECTION = builder
                .comment("允许通过方法名/字段名反射猜测其他模组的配方耗时（默认开启）。",
                        "Allow guessing other mods' recipe durations by reflected method/field names (on by default).",
                        "只影响没有专门适配的模组；原版烹饪与已知模组始终可读。",
                        "Only affects mods without a dedicated rule; vanilla cooking and known mods keep working.")
                .define("prefillRecipeTimeReflection", true);
        PREFILL_MACHINE_BASE_TIME = builder
                .comment("配方对象上没有耗时字段时（Mekanism / AE2 这类），运行时实例化该类别的机器实体并读它的基础耗时。",
                        "When the recipe object carries no duration (Mekanism / AE2), instantiate the category's machine and read its base time at runtime.",
                        "不维护任何静态数值表；失败时保持 1t。",
                        "No static lookup table is kept; falls back to 1t on failure.")
                .define("prefillMachineBaseTime", true);
        builder.pop();

        SPEC = builder.build();
    }

    private GraphLayoutConfig() {
    }

    /**
     * @param nodeGap        同列节点间距附加量（像素）
     * @param edgeLength     列间距基准（像素）
     * @param forceIdeal     弹性布局理想边长系数（相对 edgeLength）
     * @param minEdgeLength  弹性布局中相连节点的最小中心距
     * @param edgeSaturation 连线降饱和强度（0 = 原色，1 = 纯灰）
     * @param edgeOpacity    连线基础不透明度
     * @param dimOpacity     高亮节点时其余连线的不透明度
     * @param zoomMin        缩放下限
     * @param zoomMax        缩放上限
     */
    /** 流程图配置快照（1.16.5 线是 Java 8，不能写 record）。 */
    public static final class Settings {

        private final double nodeGap;
        private final double edgeLength;
        private final double forceIdeal;
        private final double minEdgeLength;
        private final double edgeSaturation;
        private final double edgeOpacity;
        private final double dimOpacity;
        private final double zoomMin;
        private final double zoomMax;

        public Settings(double nodeGap, double edgeLength, double forceIdeal,
                        double minEdgeLength, double edgeSaturation, double edgeOpacity,
                        double dimOpacity, double zoomMin, double zoomMax) {
            this.nodeGap = nodeGap;
            this.edgeLength = edgeLength;
            this.forceIdeal = forceIdeal;
            this.minEdgeLength = minEdgeLength;
            this.edgeSaturation = edgeSaturation;
            this.edgeOpacity = edgeOpacity;
            this.dimOpacity = dimOpacity;
            this.zoomMin = zoomMin;
            this.zoomMax = zoomMax;
        }

        public double nodeGap() {
            return nodeGap;
        }

        public double edgeLength() {
            return edgeLength;
        }

        public double forceIdeal() {
            return forceIdeal;
        }

        public double minEdgeLength() {
            return minEdgeLength;
        }

        public double edgeSaturation() {
            return edgeSaturation;
        }

        public double edgeOpacity() {
            return edgeOpacity;
        }

        public double dimOpacity() {
            return dimOpacity;
        }

        public double zoomMin() {
            return zoomMin;
        }

        public double zoomMax() {
            return zoomMax;
        }
    }

    /** 当前配置快照（每帧取一次，配置界面保存后立即反映）。 */
    public static Settings current() {
        return new Settings(NODE_GAP.get(), EDGE_LENGTH.get(), FORCE_IDEAL.get(),
                MIN_EDGE_LENGTH.get(), EDGE_SATURATION.get(), EDGE_OPACITY.get(),
                DIM_OPACITY.get(), ZOOM_MIN.get(), ZOOM_MAX.get());
    }

    /** 耗时预填总开关；配置尚未加载时按默认值（开）处理。 */
    public static boolean prefillRecipeTime() {
        try {
            return PREFILL_RECIPE_TIME.get();
        } catch (RuntimeException e) {
            return true;
        } catch (LinkageError e) {
            return true;
        }
    }

    /** 反射猜测开关；配置尚未加载时按默认值（开）处理。 */
    public static boolean prefillRecipeTimeReflection() {
        try {
            return PREFILL_RECIPE_TIME_REFLECTION.get();
        } catch (RuntimeException e) {
            return true;
        } catch (LinkageError e) {
            return true;
        }
    }

    /** 机器基准耗时开关；配置尚未加载时按默认值（开）处理。 */
    public static boolean prefillMachineBaseTime() {
        try {
            return PREFILL_MACHINE_BASE_TIME.get();
        } catch (RuntimeException e) {
            return true;
        } catch (LinkageError e) {
            return true;
        }
    }

    /** 显示取整黏附阈值；配置尚未加载时按默认值 1e-10 处理。 */
    public static double valueSnapTolerance() {
        try {
            return VALUE_SNAP_TOLERANCE.get();
        } catch (RuntimeException | LinkageError e) {
            return 1.0E-10;
        }
    }
}
