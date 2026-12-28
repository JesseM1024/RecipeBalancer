package com.jessetech.recipebalancer.mc.screen;

import com.jessetech.recipebalancer.RecipeBalancerMod;
import com.jessetech.recipebalancer.core.io.AtomicFiles;
import com.jessetech.recipebalancer.core.io.PropertiesFile;
import com.jessetech.recipebalancer.core.time.TimeExpression;
import net.minecraftforge.fml.loading.FMLPaths;

import java.io.IOException;
import java.io.StringWriter;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.Properties;

/**
 * 最近使用过的不同缩放系数历史（实例级，写 config，跨存档生效）。
 *
 * <p>保存用户敲进去的原始表达式（如 {@code 1/9/10}），按解析后的数值去重：
 * 同一个系数再次使用会移到最前并替换为最新的写法。
 */
final class FactorHistory {

    /** 最多记住的不同系数个数（一行 4 个，两行）。 */
    static final int MAX = 8;

    private static final Path PATH = FMLPaths.CONFIGDIR.get()
            .resolve("recipebalancer").resolve("ui_factor_history.properties");
    private static final List<String> VALUES = new ArrayList<String>();

    static {
        load();
    }

    private FactorHistory() {
    }

    /** 最近使用的系数表达式，最新的在前。 */
    static List<String> recent() {
        return Collections.unmodifiableList(new ArrayList<String>(VALUES));
    }

    /** 记住一个系数表达式（按数值去重并移到最前），随后立即落盘。 */
    static void remember(String raw) {
        if (raw == null) {
            return;
        }
        String text = raw.trim();
        if (text.isEmpty()) {
            return;
        }
        double value;
        try {
            value = TimeExpression.evaluate(text);
        } catch (RuntimeException e) {
            return;
        }
        if (!Double.isFinite(value) || value <= 0) {
            return;
        }
        Iterator<String> iterator = VALUES.iterator();
        while (iterator.hasNext()) {
            if (sameValue(iterator.next(), value)) {
                iterator.remove();
            }
        }
        VALUES.add(0, text);
        while (VALUES.size() > MAX) {
            VALUES.remove(VALUES.size() - 1);
        }
        save();
    }

    private static boolean sameValue(String expression, double target) {
        try {
            return Double.compare(TimeExpression.evaluate(expression.trim()), target) == 0;
        } catch (RuntimeException e) {
            return false;
        }
    }

    private static void save() {
        Properties properties = new Properties();
        for (int i = 0; i < VALUES.size(); i++) {
            properties.setProperty("factor_" + (i + 1), VALUES.get(i));
        }
        try {
            StringWriter buffer = new StringWriter();
            properties.store(buffer, "RecipeBalancer recent scale factors (newest first)");
            AtomicFiles.writeString(PATH, buffer.toString());
        } catch (IOException | RuntimeException e) {
            RecipeBalancerMod.LOGGER.warn("[RecipeBalancer] 保存最近系数历史失败: {}", PATH, e);
        }
    }

    private static void load() {
        PropertiesFile.Result result = PropertiesFile.load(PATH);
        if (result.error() != null) {
            RecipeBalancerMod.LOGGER.warn("[RecipeBalancer] 最近系数历史文件损坏，已回退为空: {}",
                    PATH, result.error());
            return;
        }
        for (int i = 1; i <= MAX; i++) {
            String value = result.properties().getProperty("factor_" + i);
            if (value != null && !value.trim().isEmpty()) {
                VALUES.add(value.trim());
            }
        }
    }
}
