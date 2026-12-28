package com.jessetech.recipebalancer.mc.screen;

import com.jessetech.recipebalancer.core.time.TimeExpression;
import com.jessetech.recipebalancer.mc.i18n.Lang;
import com.jessetech.recipebalancer.mc.ui.AeStyle;
import com.jessetech.recipebalancer.mc.ui.Buttons;
import com.jessetech.recipebalancer.mc.ui.Chat;
import com.jessetech.recipebalancer.mc.ui.Draw;
import com.mojang.blaze3d.matrix.MatrixStack;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.client.gui.screen.Screen;

import java.util.ArrayList;
import java.util.List;

/** 输入一个缩放系数（支持 + - * / 与括号这类简单表达式）；下方列出最近用过的不同系数。 */
public final class FactorScreen extends RbScreen implements JeiPanelScreen {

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
    private TextFieldWidget factorBox;
    private String status = "";
    private List<String> history = new ArrayList<String>();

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
        history = new ArrayList<String>(FactorHistory.recent());
        int historyRows = (history.size() + HISTORY_COLS - 1) / HISTORY_COLS;
        panelH = BASE_PANEL_H + historyRows * HISTORY_ROW_H;
        panelX = (width - PANEL_W) / 2;
        panelY = (height - panelH) / 2;

        factorBox = new TextFieldWidget(font, panelX + 8, panelY + 28, PANEL_W - 16, 18,
                Lang.c("系数"));
        factorBox.setMaxStringLength(48);
        factorBox.setText("1");
        addButton(factorBox);

        // 最近系数：输入框下方，每行 4 个动态数值按钮，点一下直接应用
        int historyTop = panelY + 50;
        for (int i = 0; i < history.size(); i++) {
            int col = i % HISTORY_COLS;
            int row = i / HISTORY_COLS;
            int x = panelX + 8 + col * (HISTORY_BTN_W + HISTORY_GAP);
            int y = historyTop + row * HISTORY_ROW_H;
            String expression = history.get(i);
            String label = trimToWidth(expression, HISTORY_BTN_W - 4);
            addButton(Buttons.builder(Chat.literal(label),
                            b -> applyHistory(expression))
                    .bounds(x, y, HISTORY_BTN_W, HISTORY_BTN_H).build());
        }

        addButton(Buttons.builder(Lang.c("取消"), b -> minecraft.displayGuiScreen(parent))
                .bounds(panelX + 8, panelY + panelH - 26, 88, 20).build());
        addButton(Buttons.builder(Lang.c("确定"), b -> confirm())
                .bounds(panelX + PANEL_W - 96, panelY + panelH - 26, 88, 20).build());
        setListener(factorBox);
    }

    private String trimToWidth(String text, int maxWidth) {
        if (font.getStringWidth(text) <= maxWidth) {
            return text;
        }
        int cut = text.length();
        while (cut > 0 && font.getStringWidth(text.substring(0, cut)) > maxWidth) {
            cut--;
        }
        return text.substring(0, cut);
    }

    private void confirm() {
        double factor = parseFactor(factorBox.getText());
        if (Double.isNaN(factor)) {
            status = Lang.t("系数无效");
            return;
        }
        FactorHistory.remember(factorBox.getText());
        callback.accept(factor);
        minecraft.displayGuiScreen(parent);
    }

    private void applyHistory(String expression) {
        double factor = parseFactor(expression);
        if (Double.isNaN(factor)) {
            status = Lang.t("系数无效");
            return;
        }
        callback.accept(factor);
        minecraft.displayGuiScreen(parent);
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
    public void renderBackground(MatrixStack pose) {
        Draw graphics = new Draw(pose, this);
        graphics.fill(0, 0, width, height, 0xB0101010);
        AeStyle.panel(graphics, panelX, panelY, PANEL_W, panelH);
        AeStyle.header(graphics, panelX, panelY, PANEL_W, 20);
        graphics.drawString(font, Lang.t(title), panelX + 8, panelY + 6, AeStyle.TEXT, false);
        String hint = status.isEmpty() ? Lang.t("支持 + - * / 和括号") : status;
        graphics.drawString(font, hint, panelX + 8, hintY(),
                status.isEmpty() ? AeStyle.MUTED : AeStyle.ACCENT, false);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == 257 || keyCode == 335) {
            confirm();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    /**
     * 1.16.5 的 {@code Minecraft#displayGuiScreen(newScreen)} 会回调<b>旧屏</b>的
     * {@code onClose()}，所以这里只能做收尾、绝不能再切屏，否则会无限递归。
     */
    @Override
    public void onClose() {
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    // JEI 面板定位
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
}
