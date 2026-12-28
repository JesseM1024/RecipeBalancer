package com.jessetech.recipebalancer.mc.screen;

import com.jessetech.recipebalancer.core.io.ScenarioStore;
import com.jessetech.recipebalancer.core.model.Scenario;
import com.jessetech.recipebalancer.core.model.ScenarioDraft;
import com.jessetech.recipebalancer.mc.i18n.Lang;
import com.jessetech.recipebalancer.mc.io.WorkspaceSession;
import com.jessetech.recipebalancer.mc.itemmap.ScenarioKeyNormalizer;
import com.jessetech.recipebalancer.mc.jei.JeiScreenSupport;
import com.jessetech.recipebalancer.mc.ui.AeStyle;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** 已保存配方集（场景）列表：筛选 / 载入 / 另存 / 删除。 */
public final class ScenarioListScreen extends Screen implements JeiPanelScreen {

    private static final int PANEL_W = 264;
    private static final int PANEL_H = 204;
    private static final int ROW_H = 18;

    private final BalancerScreen parent;
    private final ScenarioStore store;
    private final ScenarioDraft draft;
    private final String currentName;
    /** 目录里的全部工作区；names 是筛选后实际显示的列表。 */
    private List<String> allNames = List.of();
    private List<String> names = List.of();
    private int selected = -1;
    private double scroll;
    private String status = "";
    /** 已按下第一次「删除」等待确认的配方集名；切换选中/重载后清空。 */
    private String pendingDeleteName = "";
    private EditBox nameBox;
    private EditBox filterBox;
    private Button deleteButton;

    private int panelX = 20;
    private int panelY = 10;
    private int listY;
    private int listH;

    public ScenarioListScreen(BalancerScreen parent, ScenarioStore store,
                              ScenarioDraft draft, String currentName) {
        super(Lang.c("配方集"));
        this.parent = parent;
        this.store = store;
        this.draft = draft;
        this.currentName = currentName == null ? "" : currentName;
    }

    @Override
    protected void init() {
        panelX = (width - PANEL_W) / 2;
        panelY = (height - PANEL_H) / 2;
        listY = panelY + 28;
        listH = PANEL_H - 104;
        allNames = new ArrayList<>(store.names());
        scroll = 0;

        // 标题右侧的筛选框：只过滤列表显示，不动磁盘数据
        String query = filterBox == null ? "" : filterBox.getValue();
        int titleW = font.width(Lang.t("配方集"));
        int filterX = panelX + 8 + titleW + 6;
        filterBox = new EditBox(font, filterX, panelY + 3,
                Math.max(48, panelX + PANEL_W - 8 - filterX), 14, Lang.c("筛选"));
        filterBox.setMaxLength(40);
        filterBox.setHint(Lang.c("筛选"));
        filterBox.setResponder(value -> applyFilter());
        filterBox.setValue(query);
        addRenderableWidget(filterBox);

        nameBox = new EditBox(font, panelX + 8, panelY + PANEL_H - 52, 150, 18,
                Lang.c("配方集名"));
        nameBox.setMaxLength(48);
        nameBox.setValue(currentName.isBlank() ? WorkspaceSession.DEFAULT_NAME : currentName);
        addRenderableWidget(nameBox);

        addRenderableWidget(Button.builder(Lang.c("存储为"), b -> saveCurrent())
                .bounds(panelX + 164, panelY + PANEL_H - 53, 44, 20).build());
        deleteButton = addRenderableWidget(Button.builder(deleteLabel(), b -> deleteSelected())
                .bounds(panelX + 212, panelY + PANEL_H - 53, 44, 20).build());
        addRenderableWidget(Button.builder(Lang.c("返回"), b -> minecraft.setScreen(parent))
                .bounds(panelX + 8, panelY + PANEL_H - 27, 80, 20).build());
        // 底行中间：打开工作区文件夹（用于在文件管理器里直接复制/粘贴配方集 json）
        addRenderableWidget(Button.builder(Lang.c("打开文件夹"), b -> openFolder())
                .bounds(panelX + 92, panelY + PANEL_H - 27, 80, 20).build());
        // 右下角：读取选中项（与右键载入等价，方便不做右键操作）
        addRenderableWidget(Button.builder(Lang.c("读取"), b -> loadSelected())
                .bounds(panelX + PANEL_W - 8 - 80, panelY + PANEL_H - 27, 80, 20).build());
        applyFilter();
        JeiScreenSupport.notifyGuiInit(this);
    }

    /** 按筛选框内容重建可见列表；筛选变化时清掉选中与滚动。 */
    private void applyFilter() {
        String query = filterBox == null
                ? "" : filterBox.getValue().trim().toLowerCase(Locale.ROOT);
        List<String> filtered = new ArrayList<>();
        for (String name : allNames) {
            if (query.isEmpty() || name.toLowerCase(Locale.ROOT).contains(query)) {
                filtered.add(name);
            }
        }
        names = filtered;
        selected = -1;
        scroll = 0;
        disarmDelete();
    }

    /** 磁盘变动后重新读取并保持当前筛选。 */
    private void reloadNames() {
        allNames = new ArrayList<>(store.names());
        applyFilter();
    }

    private Component deleteLabel() {
        return Lang.c(pendingDeleteName.isEmpty() ? "删除" : "确认删除");
    }

    private void disarmDelete() {
        pendingDeleteName = "";
        if (deleteButton != null) {
            deleteButton.setMessage(deleteLabel());
        }
    }

    private void saveCurrent() {
        try {
            String name = WorkspaceSession.nameOf(nameBox.getValue());
            store.save(name, ScenarioKeyNormalizer.normalize(draft.toScenario()));
            nameBox.setValue(name);
            // 另存后主界面跟随新名字，避免之后继续写回旧工作区
            parent.onWorkspaceNamed(name);
            reloadNames();
            status = Lang.t("已保存: %s", name);
        } catch (RuntimeException e) {
            status = Lang.t("保存失败: %s", e.getMessage());
        }
    }

    private void deleteSelected() {
        if (selected < 0 || selected >= names.size()) {
            disarmDelete();
            status = Lang.t("先选中一个配方集");
            return;
        }
        String name = names.get(selected);
        // 两次点击确认：第一次只上膛，第二次删同一个选中项才真正删除
        if (!name.equals(pendingDeleteName)) {
            pendingDeleteName = name;
            if (deleteButton != null) {
                deleteButton.setMessage(deleteLabel());
            }
            status = Lang.t("再次点击「删除」确认删除: %s", name);
            return;
        }
        try {
            store.delete(name);
            pendingDeleteName = "";
            applyFilter();
            if (deleteButton != null) {
                deleteButton.setMessage(deleteLabel());
            }
            status = Lang.t("已删除: %s", name);
        } catch (RuntimeException e) {
            disarmDelete();
            status = Lang.t("删除失败: %s", e.getMessage());
        }
    }

    /** 打开配方集文件夹（工作区 json 所在目录），交给系统文件管理器。 */
    private void openFolder() {
        Path directory = store.directory();
        try {
            Files.createDirectories(directory);
            // 1.20.1 的 Util.OS 只有 openFile/openUri（openPath 是后续版本才有的）
            Util.getPlatform().openFile(directory.toFile());
            status = Lang.t("已打开配方集文件夹");
        } catch (Exception e) {
            status = Lang.t("打开文件夹失败: %s", e.getMessage());
        }
    }

    /** 读取按钮：载入当前选中的配方集。 */
    private void loadSelected() {
        if (selected < 0 || selected >= names.size()) {
            status = Lang.t("先选中一个配方集");
            return;
        }
        load(names.get(selected));
    }

    private void load(String name) {
        try {
            // 工作区允许未填完（目标/配方为空），用草稿宽松读取
            Scenario scenario = store.loadDraft(name);
            draft.loadFrom(ScenarioKeyNormalizer.normalize(scenario));
            parent.onScenarioLoaded(name);
            minecraft.setScreen(parent);
        } catch (RuntimeException e) {
            status = Lang.t("载入失败: %s", e.getMessage());
        }
    }

    @Override
    public void renderBackground(GuiGraphics graphics) {
        graphics.fill(0, 0, width, height, 0xB0101010);
        AeStyle.panel(graphics, panelX, panelY, PANEL_W, PANEL_H);
        AeStyle.header(graphics, panelX, panelY, PANEL_W, 20);
        graphics.drawString(font, Lang.t("配方集"), panelX + 8, panelY + 6, AeStyle.TEXT, false);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        // 1.20.1 的 Screen.render 不会自动调 renderBackground，这里手动铺底
        renderBackground(graphics);
        super.render(graphics, mouseX, mouseY, partialTick);

        AeStyle.subPanel(graphics, panelX + 4, listY, PANEL_W - 8, listH);
        graphics.enableScissor(panelX + 4, listY, panelX + PANEL_W - 4, listY + listH);
        double maxScroll = Math.max(0, names.size() * ROW_H - listH);
        scroll = Math.max(0, Math.min(scroll, maxScroll));
        if (names.isEmpty()) {
            String empty = allNames.isEmpty() ? "（没有已保存的配方集）" : "（没有匹配的配方集）";
            graphics.drawString(font, Lang.t(empty), panelX + 8, listY + 4,
                    AeStyle.MUTED, false);
        }
        for (int i = 0; i < names.size(); i++) {
            int y = listY - (int) scroll + i * ROW_H;
            if (y + ROW_H < listY || y > listY + listH) {
                continue;
            }
            boolean hover = mouseX >= panelX + 4 && mouseX < panelX + PANEL_W - 4
                    && mouseY >= y && mouseY < y + ROW_H;
            if (i == selected) {
                graphics.fill(panelX + 4, y, panelX + PANEL_W - 4, y + ROW_H - 1, 0x804A90D9);
            } else if (hover) {
                graphics.fill(panelX + 4, y, panelX + PANEL_W - 4, y + ROW_H - 1, 0x303A6EA5);
            }
            graphics.drawString(font, names.get(i), panelX + 8, y + 5, AeStyle.TEXT, false);
        }
        graphics.disableScissor();

        // 名称框/另存/删除上方的空白行：左边状态，右边常驻操作提示
        int infoY = panelY + PANEL_H - 68;
        String hint = Lang.t("左键选中 · 右键载入");
        int hintW = font.width(hint);
        if (!status.isEmpty()) {
            graphics.drawString(font, font.plainSubstrByWidth(status,
                            Math.max(0, PANEL_W - 16 - hintW - 4)),
                    panelX + 8, infoY, AeStyle.ACCENT, false);
        }
        graphics.drawString(font, hint, panelX + PANEL_W - 8 - hintW, infoY,
                AeStyle.MUTED, false);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (mouseX >= panelX + 4 && mouseX < panelX + PANEL_W - 4
                && mouseY >= listY && mouseY < listY + listH) {
            int index = (int) ((mouseY - listY + scroll) / ROW_H);
            if ((button == 0 || button == 1) && index >= 0 && index < names.size()) {
                if (index != selected) {
                    disarmDelete();
                }
                selected = index;
                if (button == 1) {
                    // 右键直接载入；左键只是选中，避免误点把当前草稿顶掉
                    load(names.get(index));
                }
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollY) {
        if (mouseX >= panelX && mouseY >= listY && mouseY < listY + listH) {
            scroll -= scrollY * ROW_H * 2;
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollY);
    }

    @Override
    public void onClose() {
        if (minecraft != null) {
            minecraft.setScreen(parent);
        }
    }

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
        return PANEL_W;
    }

    @Override
    public int jeiGuiHeight() {
        return PANEL_H;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
