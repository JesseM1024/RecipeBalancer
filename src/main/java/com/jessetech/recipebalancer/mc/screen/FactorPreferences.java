package com.jessetech.recipebalancer.mc.screen;

import com.jessetech.recipebalancer.RecipeBalancerMod;
import com.jessetech.recipebalancer.core.io.AtomicFiles;
import com.jessetech.recipebalancer.core.io.PropertiesFile;
import com.jessetech.recipebalancer.mc.io.GamePaths;

import java.io.IOException;
import java.io.StringWriter;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Properties;

/**
 * 快捷系数槽位：整个游戏实例共用（写 config，跨存档/世界生效）。
 *
 * <p>存的是用户敲进去的原始表达式（如 {@code 1/9/10}），点应用时才解析，
 * 这样下次打开界面看到的仍是可编辑的表达式，而不是被量化后的十进制数。
 */
final class FactorPreferences {

    /** 两列两行，共四个槽位。 */
    static final int COUNT = 4;

    private static Path path() {
        return GamePaths.configDir().resolve("recipebalancer").resolve("ui_factors.properties");
    }

    private static final Properties PROPERTIES = new Properties();
    private static final String[] VALUES = new String[COUNT];

    static {
        Arrays.fill(VALUES, "1");
        load();
    }

    private FactorPreferences() {
    }

    static String get(int index) {
        return index >= 0 && index < COUNT ? VALUES[index] : "1";
    }

    /** 只改内存；批量修改后自行调 {@link #save()}。 */
    static void put(int index, String value) {
        if (index < 0 || index >= COUNT) {
            return;
        }
        String text = value == null ? "" : value.trim();
        VALUES[index] = text.isEmpty() ? "1" : text;
    }

    static void save() {
        for (int i = 0; i < COUNT; i++) {
            PROPERTIES.setProperty("factor_" + (i + 1), VALUES[i]);
        }
        Path path = path();
        try {
            StringWriter buffer = new StringWriter();
            PROPERTIES.store(buffer, "RecipeBalancer quick factors (shared by all worlds)");
            AtomicFiles.writeString(path, buffer.toString());
        } catch (IOException | RuntimeException e) {
            RecipeBalancerMod.LOGGER.warn("[RecipeBalancer] 保存快捷系数偏好失败: {}", path, e);
        }
    }

    private static void load() {
        Path path = path();
        PropertiesFile.Result result = PropertiesFile.load(path);
        if (result.error() != null) {
            PROPERTIES.clear();
            RecipeBalancerMod.LOGGER.warn("[RecipeBalancer] 快捷系数偏好文件损坏，已回退默认值: {}",
                    path, result.error());
            return;
        }
        PROPERTIES.clear();
        PROPERTIES.putAll(result.properties());
        for (int i = 0; i < COUNT; i++) {
            String value = PROPERTIES.getProperty("factor_" + (i + 1));
            if (value != null && !value.trim().isEmpty()) {
                VALUES[i] = value.trim();
            }
        }
    }
}
