package com.jessetech.recipebalancer.mc.screen;

import com.jessetech.recipebalancer.core.time.TimeExpression;
import com.jessetech.recipebalancer.mc.i18n.Lang;
import com.jessetech.recipebalancer.mc.jei.JeiScreenSupport;
import com.jessetech.recipebalancer.mc.ui.AeStyle;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/** 输入一个缩放系数（支持 + - * / 与括号这类简单表达式）；下方列出最近用过的不同系数。 */
public final class FactorScreen extends Screen implements JeiPanelScreen {

    public interface Callback {
        void accept(double factor);
    }

    private static final int PANEL_W = 224;
    private static final int BASE_PANEL_H = 96;
    private static final int HISTORY_COLS = 4;
    private static final int HISTORY_BTN_W = 50;
    private static final int HISTORY_BTN_H = 14;
    private static final int HISTORY_GAP = 2;
    private static final int HISTORY_ROW_H = 16;

    private final Screen parent;
    private final String title;
    private final Callback callback;
    private EditBox factorBox;
    private String status = "";
    private List<String> history = List.of();

    private int panelX = 20;
    private int panelY = 10;
    private int panelH = BASE_PANEL_H;

    public FactorScreen(Screen parent, String title, Callback callback) {
        super(Lang.c(title));
        this.parent = parent;
        this.title = title;
        this.callback = callback;
    }

    @Override
    protected void init() {
        history = new ArrayList<>(FactorHistory.recent());
        int historyRows = (history.size() + HISTORY_COLS - 1) / HISTORY_COLS;
        panelH = BASE_PANEL_H + historyRows * HISTORY_ROW_H;
        panelX = (width - PANEL_W) / 2;
        panelY = (height - panelH) / 2;

        factorBox = new EditBox(font, panelX + 8, panelY + 28, PANEL_W - 16, 18,
                Lang.c("系数"));
        factorBox.setMaxLength(48);
        factorBox.setValue("1");
        addRenderableWidget(factorBox);

        // 最近系数：输入框下方，每行 4 个动态数值按钮，点一下直接应用
        int historyTop = panelY + 50;
        for (int i = 0; i < history.size(); i++) {
            int col = i % HISTORY_COLS;
            int row = i / HISTORY_COLS;
            int x = panelX + 8 + col * (HISTORY_BTN_W + HISTORY_GAP);
            int y = historyTop + row * HISTORY_ROW_H;
            String expression = history.get(i);
            String label = font.plainSubstrByWidth(expression, HISTORY_BTN_W - 4);
            addRenderableWidget(Button.builder(Component.literal(label),
                            b -> applyHistory(expression))
                    .bounds(x, y, HISTORY_BTN_W, HISTORY_BTN_H).build());
        }

        addRenderableWidget(Button.builder(Lang.c("取消"), b -> minecraft.setScreen(parent))
                .bounds(panelX + 8, panelY + panelH - 26, 88, 20).build());
        addRenderableWidget(Button.builder(Lang.c("确定"), b -> confirm())
                .bounds(panelX + PANEL_W - 96, panelY + panelH - 26, 88, 20).build());
        setInitialFocus(factorBox);
        JeiScreenSupport.notifyGuiInit(this);
    }

    private void confirm() {
        double factor = parseFactor(factorBox.getValue());
        if (Double.isNaN(factor)) {
            status = Lang.t("系数无效");
            return;
        }
        FactorHistory.remember(factorBox.getValue());
        callback.accept(factor);
        minecraft.setScreen(parent);
    }

    private void applyHistory(String expression) {
        double factor = parseFactor(expression);
        if (Double.isNaN(factor)) {
            status = Lang.t("系数无效");
            return;
        }
        callback.accept(factor);
        minecraft.setScreen(parent);
    }

    /** 解析并校验系数（有限且为正）；无效时返回 NaN。 */
    private static double parseFactor(String expression) {
        try {
            double factor = TimeExpression.evaluate(expression.trim());
            if (Double.isFinite(factor) && factor > 0) {
                return factor;
            }
        } catch (RuntimeException ignored) {
            // 落到无效
        }
        return Double.NaN;
    }

    private int hintY() {
        int historyRows = (history.size() + HISTORY_COLS - 1) / HISTORY_COLS;
        return panelY + 52 + historyRows * HISTORY_ROW_H;
    }

    @Override
    public void renderBackground(GuiGraphics graphics) {
        graphics.fill(0, 0, width, height, 0xB0101010);
        AeStyle.panel(graphics, panelX, panelY, PANEL_W, panelH);
        AeStyle.header(graphics, panelX, panelY, PANEL_W, 20);
        graphics.drawString(font, Lang.t(title), panelX + 8, panelY + 6, AeStyle.TEXT, false);
        String hint = status.isEmpty() ? Lang.t("支持 + - * / 和括号") : status;
        graphics.drawString(font, hint, panelX + 8, hintY(),
                status.isEmpty() ? AeStyle.MUTED : AeStyle.ACCENT, false);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        // 1.20.1 的 Screen.render 不会自动调 renderBackground，这里手动铺底
        renderBackground(graphics);
        super.render(graphics, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == 257 || keyCode == 335) {
            confirm();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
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
        return panelH;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
