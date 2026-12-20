package com.jessetech.recipebalancer.mc.screen;

import com.jessetech.recipebalancer.RecipeBalancerMod;
import com.jessetech.recipebalancer.core.io.AtomicFiles;
import com.jessetech.recipebalancer.core.io.PropertiesFile;
import com.jessetech.recipebalancer.core.time.RateUnit;
import com.jessetech.recipebalancer.core.time.TimeUnit;
import com.jessetech.recipebalancer.mc.io.GamePaths;

import java.io.IOException;
import java.io.StringWriter;
import java.nio.file.Path;
import java.util.Properties;

/** 记住上次使用的耗时/速率单位（UI 偏好，不写进场景 schema）。 */
final class UnitPreferences {

    private static Path path() {
        return GamePaths.configDir().resolve("recipebalancer").resolve("ui_units.properties");
    }

    private static final Properties PROPERTIES = new Properties();
    private static TimeUnit timeUnit;
    private static RateUnit rateUnit;

    static {
        load();
    }

    private UnitPreferences() {
    }

    static TimeUnit timeUnit(TimeUnit fallback) {
        return timeUnit == null ? fallback : timeUnit;
    }

    static RateUnit rateUnit(RateUnit fallback) {
        return rateUnit == null ? fallback : rateUnit;
    }

    static void setTimeUnit(TimeUnit unit) {
        if (unit != null) {
            timeUnit = unit;
            PROPERTIES.setProperty("time_unit", unit.name());
            save();
        }
    }

    static void setRateUnit(RateUnit unit) {
        if (unit != null) {
            rateUnit = unit;
            PROPERTIES.setProperty("rate_unit", unit.name());
            save();
        }
    }

    private static void load() {
        Path path = path();
        PropertiesFile.Result result = PropertiesFile.load(path);
        if (result.error() != null) {
            PROPERTIES.clear();
            RecipeBalancerMod.LOGGER.warn("[RecipeBalancer] 单位偏好文件损坏，已回退默认值: {}",
                    path, result.error());
            return;
        }
        PROPERTIES.clear();
        PROPERTIES.putAll(result.properties());
        String time = PROPERTIES.getProperty("time_unit");
        String rate = PROPERTIES.getProperty("rate_unit");
        if (time != null) {
            try {
                timeUnit = TimeUnit.valueOf(time);
            } catch (IllegalArgumentException ignored) {
            }
        }
        if (rate != null) {
            try {
                rateUnit = RateUnit.valueOf(rate);
            } catch (IllegalArgumentException ignored) {
            }
        }
    }

    private static void save() {
        Path path = path();
        try {
            StringWriter buffer = new StringWriter();
            PROPERTIES.store(buffer, "RecipeBalancer UI unit preferences");
            AtomicFiles.writeString(path, buffer.toString());
        } catch (IOException | RuntimeException e) {
            RecipeBalancerMod.LOGGER.warn("[RecipeBalancer] 保存单位偏好失败: {}", path, e);
        }
    }
}
