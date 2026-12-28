package com.jessetech.recipebalancer.mc.screen;

import net.minecraft.util.text.TextComponentString;
import com.jessetech.recipebalancer.core.util.J8;

import com.jessetech.recipebalancer.core.model.Recipe;
import com.jessetech.recipebalancer.core.model.SolveResult;
import com.jessetech.recipebalancer.core.report.TextReporter;
import com.jessetech.recipebalancer.mc.config.GraphLayoutConfig;
import com.jessetech.recipebalancer.mc.i18n.Lang;
import com.jessetech.recipebalancer.mc.itemmap.ItemKeyMapper;
import com.jessetech.recipebalancer.mc.ui.AeStyle;
import com.jessetech.recipebalancer.mc.ui.Buttons;
import com.jessetech.recipebalancer.mc.ui.Chat;
import com.jessetech.recipebalancer.mc.ui.Draw;
import com.jessetech.recipebalancer.mc.ui.graph.SolveGraphView;

import com.jessetech.recipebalancer.mc.ui.Button;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.Style;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** 求解结果二级页：只看报告，避免一级编码界面被文字挤占。 */
public final class SolveScreen extends RbScreen implements JeiPanelScreen {

    private final GuiScreen parent;
    /** 注册名口径的报告（ingredient|/stack| 已被替换成显示名，普通物品仍是 registry id）。 */
    private final String report;
    private final boolean success;
    private final SolveResult result;
    private final List<Recipe> recipes;
    private final Map<String, Double> targets;
    private final boolean inventoryEnabled;
    private List<String> lines = J8.list();
    private SolveGraphView graph;
    private boolean graphMode;
    private boolean graphDragging;
    private boolean graphNodeDragging;
    private double lastGraphMouseX;
    private double lastGraphMouseY;
    private double scroll;
    private int panelX = 40;
    private int panelY = 40;
    private int panelW = 560;
    private int panelH = 360;
    private int textY;
    private int textH;
    private Button toggleButton;
    private Button namesButton;
    private Button layoutButton;
    private Button cleanupButton;

    /** 名称显示口径：false = 显示名（默认，如「煤炭」），true = 注册名（如 minecraft:coal）。 */
    private boolean showRegistryNames;
    /** 显示名口径的报告，切到显示名时惰性生成后缓存。 */
    private String displayReport;
    /** 启用误差消除时重新生成的注册名报告（文本页）。 */
    private String cleanedRegistryReport;
    /** 启用误差消除时的显示名报告。 */
    private String cleanedDisplayReport;
    /** 误差消除按钮状态：按有效数字位数抹掉 LP double 尾部浮点噪声。 */
    private boolean cleanupEnabled = true;

    /** 文本页原始行文本与每行在折行后的起始行号，用于右侧段落跳转。 */
    private final List<String> rawLines = new ArrayList<String>();
    private final List<Integer> rawLineStart = new ArrayList<Integer>();
    private List<SectionMark> sections = J8.list();

    private static final class SectionMark {
        final String title;
        final int displayLine;

        SectionMark(String title, int displayLine) {
            this.title = title;
            this.displayLine = displayLine;
        }
    }

    /** 右侧跳转栏可识别的报告段落标题（中文源文本；比较时按当前语言翻译）。 */
    private static final String[] SECTION_TITLES = {
            "配方运行方案（流量单位 /t）",
            "配方运行方案",
            ">>自动检测外部原料",
            ">>循环亏损物质（检测结果）",
            ">>亏损环涉及的物质",
            ">>自增殖配方启动库存",
            ">>完美循环启动投料（最小集合）",
            ">>原料输入（/t）",
            ">>原料输入",
            ">>副产物产出（/t）",
            ">>副产物产出",
            ">>设备统计",
    };

    /**
     * 报告里的注册名 token：{@code namespace:path}，**必须带上 metadata**。
     *
     * <p>1.12.2 的物品变体靠 metadata 区分（{@code thermalexpansion:augment#273}）。
     * 旧正则只吃到 {@code namespace:path} 就停了，于是把 meta 273 的升级件换成 meta 0 的名字
     * （热力学的「无效物品，请即刻销毁之」），后面再原样拼上 {@code #273} —— 文本输出里那句怪名字
     * 就是这么来的；图流程走的是完整 key，所以显示正常。
     */
    private static final Pattern REGISTRY_ID =
            Pattern.compile("[a-z0-9_.\\-]+:[a-z0-9_./\\-]+(?:#[0-9]+|:[0-9]+)?");

    // ---- 文本页段落标题配色（只作用于本页渲染，报告文本本身不变） ----
    /** 深绿：外部原料 / 循环亏损 / 亏损环 / 原料输入。 */
    private static final int TITLE_GREEN = 0xFF1E6B2E;
    /** 深红：启动库存类段落。 */
    private static final int TITLE_RED = 0xFF9E2B2B;
    /** 深褐（黄色色相）：副产物产出。 */
    private static final int TITLE_BROWN = 0xFF6B4E16;

    private static final String[] GREEN_TITLES = {
            ">>自动检测外部原料",
            ">>循环亏损物质（检测结果）",
            ">>亏损环涉及的物质",
            ">>原料输入",
            ">>原料输入（/t）",
    };
    private static final String[] RED_TITLES = {
            ">>自增殖配方启动库存",
            ">>完美循环启动投料（最小集合）",
    };
    private static final String[] BROWN_TITLES = {
            ">>副产物产出（/t）",
            ">>副产物产出",
    };

    private static Map<String, Integer> titleColors = J8.map();
    private static String titleColorsLanguage;

    public SolveScreen(GuiScreen parent, String report, boolean success) {
        this(parent, report, null, J8.list(), J8.map(), false, success);
    }

    public SolveScreen(GuiScreen parent, String report, SolveResult result,
                       List<Recipe> recipes, Map<String, Double> targets,
                       boolean inventoryEnabled, boolean success) {
        super(Lang.c("求解结果"));
        this.parent = parent;
        this.report = report;
        this.result = result;
        this.recipes = recipes == null ? J8.list() : recipes;
        this.targets = targets == null ? J8.map() : J8.mapCopy(targets);
        this.inventoryEnabled = inventoryEnabled;
        this.success = success;
    }

    @Override
    protected void init() {
        panelW = Math.min(width - 16, 760);
        panelH = Math.max(240, height - 16);
        panelX = (width - panelW) / 2;
        panelY = (height - panelH) / 2;
        textY = panelY + 26;
        textH = panelH - 58;

        rebuildLines();
        graph = success && result != null
                ? new SolveGraphView(result, recipes, targets, inventoryEnabled) : null;
        if (graph != null) {
            graph.setFloatErrorDigits(cleanupEnabled ? GraphLayoutConfig.valueSignificantDigits() : 0);
        }

        addButton(Buttons.builder(Lang.c("返回编码"), b -> minecraft.displayGuiScreen(parent))
                .bounds(panelX + 8, panelY + panelH - 26, 100, 20).build());
        namesButton = addButton(Buttons.builder(namesLabel(), b -> toggleNames())
                .bounds(panelX + 216, panelY + panelH - 26, 110, 20).build());
        namesButton.visible = !graphMode;
        cleanupButton = addButton(Buttons.builder(cleanupLabel(), b -> toggleCleanup())
                .bounds(panelX + 330, panelY + panelH - 26, 110, 20).build());
        if (graph != null) {
            toggleButton = addButton(Buttons.builder(toggleLabel(), b -> toggleView())
                    .bounds(panelX + 112, panelY + panelH - 26, 100, 20).build());
            layoutButton = addButton(Buttons.builder(layoutLabel(), b -> toggleLayout())
                    .bounds(panelX + 216, panelY + panelH - 26, 110, 20).build());
            layoutButton.visible = graphMode;
        }
    }

    /** 按当前名称口径把报告拆成可绘制的行；切换名称时整页重排。 */
    private void rebuildLines() {
        int wrapWidth = Math.max(80, panelW - 36);
        List<String> built = new ArrayList<String>();
        rawLines.clear();
        rawLineStart.clear();
        for (String raw : currentReport().split("\n", -1)) {
            rawLines.add(raw);
            rawLineStart.add(built.size());
            if (raw.isEmpty()) {
                built.add("");
            } else {
                built.addAll(font.listFormattedStringToWidth(styled(raw).getFormattedText(), wrapWidth));
            }
        }
        lines = built;
        computeSections();
    }

    /** 从原始报告行中找出可跳转的段落标题并记录其折行后的起始行。 */
    private void computeSections() {
        List<SectionMark> marks = new ArrayList<SectionMark>();
        String minTotalPrefix = Lang.t(">>最小总设备数");
        for (int i = 0; i < rawLines.size(); i++) {
            String title = rawLines.get(i).trim();
            if (title.isEmpty()) {
                continue;
            }
            boolean match = title.startsWith(minTotalPrefix);
            if (!match) {
                for (String key : SECTION_TITLES) {
                    if (title.equals(Lang.t(key))) {
                        match = true;
                        break;
                    }
                }
            }
            if (match) {
                marks.add(new SectionMark(title, rawLineStart.get(i)));
            }
        }
        sections = marks;
    }

    /** 能否用带浮点误差清理的报告（有成功结果与配方时）。 */
    private boolean canRebuildReport() {
        return result != null && result.success() && !recipes.isEmpty();
    }

    private boolean cleanupActive() {
        return cleanupEnabled && canRebuildReport();
    }

    /** 注册名口径的报告；启用误差消除时按当前有效数字位数重新生成。 */
    private String registryReport() {
        if (!cleanupActive()) {
            return report;
        }
        if (cleanedRegistryReport == null) {
            cleanedRegistryReport = Lang.report(ItemKeyMapper.prettyText(
                    TextReporter.formatPerTick(result, recipes,
                            GraphLayoutConfig.valueSignificantDigits())));
        }
        return cleanedRegistryReport;
    }

    private String currentReport() {
        String registry = registryReport();
        if (showRegistryNames) {
            return registry;
        }
        if (cleanupActive()) {
            if (cleanedDisplayReport == null) {
                cleanedDisplayReport = toDisplayNames(registry);
            }
            return cleanedDisplayReport;
        }
        if (displayReport == null) {
            displayReport = toDisplayNames(registry);
        }
        return displayReport;
    }

    /**
     * 注册名换显示名：只处理整合包里真实存在的物品/机器（{@code minecraft:coal} → 「煤炭」）。
     * 已由 {@code prettyText} 换成显示名的 {@code ingredient|…}/{@code stack|…} 不会再次出现，
     * 因此 JEI 写的流体/化学品/药水不参与切换。
     *
     * <p>配平器允许自定义物质（如手输 {@code MgCl2}，整合包里没有这个名字），
     * 这类 key 查不到对应物品，切换按钮对它们无效，原样显示。
     */
    private static String toDisplayNames(String text) {
        Matcher matcher = REGISTRY_ID.matcher(text);
        StringBuffer output = new StringBuffer(text.length() + 64);
        while (matcher.find()) {
            String key = matcher.group();
            String name = ItemKeyMapper.exists(key) ? ItemKeyMapper.reportName(key) : key;
            matcher.appendReplacement(output, Matcher.quoteReplacement(name));
        }
        matcher.appendTail(output);
        return output.toString();
    }

    private void toggleNames() {
        showRegistryNames = !showRegistryNames;
        if (namesButton != null) {
            namesButton.setMessage(namesLabel());
        }
        rebuildLines();
    }

    private ITextComponent namesLabel() {
        return Lang.c(showRegistryNames ? "名称: 注册名" : "名称: 显示名");
    }

    private ITextComponent cleanupLabel() {
        return Lang.c(cleanupEnabled ? "误差消除: 开" : "误差消除: 关");
    }

    /** 切换浮点误差清理：文本报告重新生成，流程图重算标签/设备数。 */
    private void toggleCleanup() {
        cleanupEnabled = !cleanupEnabled;
        if (cleanupButton != null) {
            cleanupButton.setMessage(cleanupLabel());
        }
        if (graph != null) {
            graph.setFloatErrorDigits(cleanupEnabled ? GraphLayoutConfig.valueSignificantDigits() : 0);
        }
        rebuildLines();
    }

    // ---- 文本页右侧段落跳转栏 ----

    /** 跳转栏各段落刻度之间的垂直间距（像素）；空间不够时自动收紧。 */
    private int sectionSpacing() {
        int count = sections.size();
        if (count <= 1) {
            return 0;
        }
        int maxSpan = Math.max(0, textH - 16);
        return Math.min(12, Math.max(1, maxSpan / (count - 1)));
    }

    /** 段落刻度在右侧轨道上的 y 坐标：上下均匀分布并整体垂直居中。 */
    private int sectionTickY(int sectionIndex) {
        int count = sections.size();
        if (count <= 1) {
            return textY + textH / 2;
        }
        int spacing = sectionSpacing();
        int span = spacing * (count - 1);
        int top = textY + textH / 2 - span / 2;
        return top + sectionIndex * spacing;
    }

    private int railLeft() {
        return panelX + panelW - 16;
    }

    private int railRight() {
        return panelX + panelW - 5;
    }

    /** 命中右侧跳转栏上的某个段落刻度，-1 表示未命中。 */
    private int sectionAt(double mouseX, double mouseY) {
        if (sections.isEmpty() || mouseX < railLeft() || mouseX > railRight() + 1
                || mouseY < textY || mouseY >= textY + textH) {
            return -1;
        }
        int count = sections.size();
        if (count == 1) {
            return Math.abs(mouseY - sectionTickY(0)) <= 6.0 ? 0 : -1;
        }
        int best = -1;
        double bestDistance = sectionSpacing() / 2.0 + 0.5;
        for (int i = 0; i < count; i++) {
            int tickY = sectionTickY(i);
            double distance = Math.abs(mouseY - tickY);
            if (distance <= bestDistance) {
                bestDistance = distance;
                best = i;
            }
        }
        return best;
    }

    private double maxScroll() {
        int lineHeight = font.FONT_HEIGHT + 1;
        return Math.max(0, lines.size() * lineHeight - textH);
    }

    private void jumpToSection(int section) {
        if (section < 0 || section >= sections.size()) {
            return;
        }
        int lineHeight = font.FONT_HEIGHT + 1;
        scroll = Math.max(0, Math.min(maxScroll(),
                sections.get(section).displayLine * (double) lineHeight));
    }

    private void drawSectionRail(Draw graphics, int mouseX, int mouseY) {
        if (sections.isEmpty() || maxScroll() <= 0) {
            return;
        }
        int lineHeight = font.FONT_HEIGHT + 1;
        int scrollLine = (int) Math.round(scroll / lineHeight);
        int hovered = sectionAt(mouseX, mouseY);
        int active = -1;
        for (int i = 0; i < sections.size(); i++) {
            if (sections.get(i).displayLine <= scrollLine + 1) {
                active = i;
            }
        }
        int x2 = railRight();
        for (int i = 0; i < sections.size(); i++) {
            int y = sectionTickY(i);
            int width = i == hovered ? 10 : (i == active ? 8 : 5);
            int color = i == hovered ? 0xFFFFFFFF
                    : (i == active ? AeStyle.ACCENT_LIGHT : 0xFF8A8A8A);
            graphics.fill(x2 - width, y, x2, y + 1, color);
        }
        if (hovered >= 0) {
            graphics.renderComponentTooltip(font,
                    J8.list(Chat.literal(sections.get(hovered).title)),
                    mouseX, mouseY);
        }
    }

    /** 段落标题按 {@link #titleColor(String)} 上色，其余行保持默认正文色。 */
    private ITextComponent styled(String raw) {
        int color = titleColor(raw);
        return color == 0
                ? Chat.literal(raw)
                : Chat.literal(raw).setStyle(Chat.styleRgb(color));
    }

    /**
     * 标题行在段落上属于哪一类的查表：键是当前语言下的标题文本（中文源文本或语言文件的译文），
     * 因此中英文共用同一套规则；语言切换后按 {@link Lang#languageCode()} 重建。
     */
    private static int titleColor(String line) {
        String title = line.trim();
        if (!title.startsWith(">>")) {
            return 0;
        }
        String language = Lang.languageCode();
        if (!language.equals(titleColorsLanguage)) {
            Map<String, Integer> built = new HashMap<>();
            for (String key : GREEN_TITLES) {
                built.put(Lang.t(key), TITLE_GREEN);
            }
            for (String key : RED_TITLES) {
                built.put(Lang.t(key), TITLE_RED);
            }
            for (String key : BROWN_TITLES) {
                built.put(Lang.t(key), TITLE_BROWN);
            }
            titleColors = J8.mapCopy(built);
            titleColorsLanguage = language;
        }
        return titleColors.getOrDefault(title, 0);
    }

    private ITextComponent toggleLabel() {
        return Lang.c(graphMode ? "文本输出" : "流程图");
    }

    /** 布局按钮：显示当前模式，点一下在分层 / 弹性之间切换。 */
    private ITextComponent layoutLabel() {
        boolean force = graph != null
                && graph.layoutMode() == SolveGraphView.LayoutMode.FORCE;
        return Lang.c(force ? "布局: 弹性" : "布局: 分层");
    }

    private void toggleLayout() {
        if (graph == null) {
            return;
        }
        graph.toggleLayoutMode();
        if (layoutButton != null) {
            layoutButton.setMessage(layoutLabel());
        }
        graph.resetCamera(panelW - 8, textH);
    }

    private void toggleView() {
        graphMode = !graphMode;
        if (toggleButton != null) {
            toggleButton.setMessage(toggleLabel());
        }
        if (layoutButton != null) {
            layoutButton.visible = graphMode;
        }
        if (namesButton != null) {
            namesButton.visible = !graphMode;
        }
        if (!graphMode) {
            scroll = 0;
        } else if (graph != null) {
            graph.resetCamera(panelW - 8, textH);
        }
    }

    @Override
    public void drawBackground(int tint) {
        Draw graphics = new Draw(this);
        graphics.fill(0, 0, width, height, 0xD0101010);
        AeStyle.panel(graphics, panelX, panelY, panelW, panelH);
        AeStyle.header(graphics, panelX, panelY, panelW, 20);
        graphics.drawString(font, Lang.t(success ? "求解成功" : "求解失败"),
                panelX + 8, panelY + 6,
                success ? 0xFF1E6B2E : AeStyle.WARN, false);
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        Draw graphics = new Draw(this);
        super.drawScreen(mouseX, mouseY, partialTicks);

        AeStyle.subPanel(graphics, panelX + 4, textY, panelW - 8, textH);
        if (graphMode && graph != null) {
            renderGraph(graphics, mouseX, mouseY);
            return;
        }
        graphNodeDragging = false;

        int lineHeight = font.FONT_HEIGHT + 1;
        double maxScroll = Math.max(0, lines.size() * lineHeight - textH);
        scroll = Math.max(0, Math.min(scroll, maxScroll));

        graphics.enableScissor(panelX + 4, textY, panelX + panelW - 4, textY + textH);
        int y = textY + 2 - (int) scroll;
        for (String line : lines) {
            if (y + font.FONT_HEIGHT >= textY && y <= textY + textH) {
                graphics.drawString(font, line, panelX + 8, y, AeStyle.TEXT, false);
            }
            y += lineHeight;
        }
        graphics.disableScissor();

        if (maxScroll > 0) {
            graphics.drawString(font, Lang.t("滚轮滚动"),
                    panelX + panelW - 64, panelY + panelH - 21, AeStyle.MUTED, false);
        }
        // 工具栏提示本身也是 tooltip，放在最后画，避免被「滚轮滚动」等文字压住
        drawSectionRail(graphics, mouseX, mouseY);
    }

    private void renderGraph(Draw graphics, int mouseX, int mouseY) {
        graph.render(graphics, font, panelX + 4, textY, panelW - 8, textH);
        if (!graphNodeDragging) {
            graph.renderTooltip(graphics, font, mouseX, mouseY);
        }
    }

    private boolean inGraphArea(double mouseX, double mouseY) {
        return mouseX >= panelX + 4 && mouseX < panelX + panelW - 4
                && mouseY >= textY && mouseY < textY + textH;
    }

    @Override
    protected boolean onMouseClicked(int mouseX, int mouseY, int button) {
        if (graphMode && graph != null && button == 0 && inGraphArea(mouseX, mouseY)) {
            if (graph.beginNodeDrag(mouseX, mouseY)) {
                graphNodeDragging = true;
                graphDragging = false;
            } else {
                // 左键点空白只平移，不取消选中（拖动画面时选中高亮保持）
                graphDragging = true;
                graphNodeDragging = false;
                lastGraphMouseX = mouseX;
                lastGraphMouseY = mouseY;
            }
            return true;
        }
        if (graphMode && graph != null && button == 1 && inGraphArea(mouseX, mouseY)) {
            // 右键点空白处取消选中；点节点则保留
            graph.clearSelectionOnRightClick(mouseX, mouseY);
            return true;
        }
        if (!graphMode && button == 0) {
            int section = sectionAt(mouseX, mouseY);
            if (section >= 0) {
                jumpToSection(section);
                return true;
            }
        }
        return false;
    }

    /** 1.12.2 的拖拽回调（1.16.5 的 {@code mouseDragged}）。 */
    @Override
    protected void mouseClickMove(int mouseX, int mouseY, int clickedMouseButton,
                                  long timeSinceLastClick) {
        if (graphNodeDragging && graph != null) {
            graph.dragNodeTo(mouseX, mouseY);
            return;
        }
        if (graphDragging && graph != null) {
            graph.panBy(mouseX - lastGraphMouseX, mouseY - lastGraphMouseY);
            lastGraphMouseX = mouseX;
            lastGraphMouseY = mouseY;
            return;
        }
        super.mouseClickMove(mouseX, mouseY, clickedMouseButton, timeSinceLastClick);
    }

    /** 1.12.2 的抬起回调（返回 void）。 */
    @Override
    protected void mouseReleased(int mouseX, int mouseY, int state) {
        super.mouseReleased(mouseX, mouseY, state);
        if (graphNodeDragging && graph != null) {
            graph.endNodeDrag();
            graphNodeDragging = false;
            return;
        }
        if (graphDragging) {
            graphDragging = false;
        }
    }

    /** 1.18.2：只有纵向滚动，签名比 1.20+ 少一个 scrollX。 */
    @Override
    protected boolean onMouseScrolled(double delta) {
        if (graphMode && graph != null) {
            if (inGraphArea(mouseX, mouseY)) {
                graph.zoomAt(mouseX - (panelX + 4), mouseY - textY,
                        Math.pow(1.18, delta));
            }
            return true;
        }
        scroll -= delta * (font.FONT_HEIGHT + 1) * 3;
        return true;
    }

    /**
     * 1.16.5 的 {@code Minecraft#displayGuiScreen(newScreen)} 会回调<b>旧屏</b>的
     * {@code onClose()}，所以这里只能做收尾、绝不能再切屏，否则会无限递归。
     */
    @Override
    public void onGuiClosed() {
    }

    /** ESC 返回上一级（按钮里的 displayGuiScreen 同理，都不会递归）。 */
    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == 256 && modifiers == 0) {
            if (minecraft != null) {
                minecraft.displayGuiScreen(parent);
            }
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }

    // JEI 面板定位：结果页也要报面板区域，否则 JEI 不认为它「有 GUI」
    @Override
    public int jeiGuiLeft() {
        return panelX;
    }

    @Override
    public int jeiGuiTop() {
        return panelY;
    }

    @Override
    public int jeiGuiWidth() {
        return panelW;
    }

    @Override
    public int jeiGuiHeight() {
        return panelH;
    }
}
