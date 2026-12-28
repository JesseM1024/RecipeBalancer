package com.jessetech.recipebalancer.core;

import com.jessetech.recipebalancer.core.model.FloatError;
import com.jessetech.recipebalancer.core.model.Recipe;
import com.jessetech.recipebalancer.core.model.SolveResult;
import com.jessetech.recipebalancer.core.report.TextReporter;
import com.jessetech.recipebalancer.core.util.J8;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 浮点误差清理：按有效数字位数抹掉 LP double 尾部噪声。 */
class FloatErrorTest {

    private static final int DIGITS = FloatError.DEFAULT_SIGNIFICANT_DIGITS;

    @Test
    void cleansFloatingNoiseBySignificantDigits() {
        assertEquals(2.0, FloatError.clean(2.0000000000000004, DIGITS), 0.0);
        assertEquals(2.0, FloatError.clean(1.9999999999999998, DIGITS), 0.0);
        assertEquals(3.0, FloatError.clean(3.00000000009, DIGITS), 0.0);
        assertEquals(0.12342, FloatError.clean(0.1234200000000012, DIGITS), 0.0);
        assertEquals(12345.6789, FloatError.clean(12345.678900000002, DIGITS), 0.0);
        // 第 10 位有效数字起按四舍五入收敛
        assertEquals(0.123456789, FloatError.clean(0.1234567894, DIGITS), 0.0);
        // 关闭清理时原样返回
        assertEquals(2.0000000000000004, FloatError.clean(2.0000000000000004, 0), 0.0);
        assertEquals(0.0, FloatError.clean(0.0, DIGITS), 0.0);
    }

    @Test
    void reportCleanupFixesCeilAndFlows() {
        // 并行数 2.0000000000000004：关闭清理时 ceil 会放大成 3 台
        Recipe recipe = new Recipe(J8.map("a", 1.0), J8.map("b", 1.0000000000000004), 1.0, "m");
        Map<String, Double> outputs = new LinkedHashMap<String, Double>();
        outputs.put("b", 2.0000000000000004);
        Map<String, Double> equipment = new LinkedHashMap<String, Double>();
        equipment.put("m", 2.0000000000000004);
        SolveResult result = new SolveResult(J8.list(2.0000000000000004), J8.<String, Double>emptyMap(),
                J8.map("a", 2.0), outputs, equipment, 2L, J8.set("a"), J8.<String, Double>emptyMap(),
                J8.<String, Double>emptyMap(), true, "OK");

        String raw = TextReporter.format(result, J8.list(recipe));
        assertTrue(raw.contains("需要设备数: 3"), raw);

        String cleaned = TextReporter.formatPerTick(result, J8.list(recipe), DIGITS);
        assertTrue(cleaned.contains("设备并行数: 2.000"), cleaned);
        assertTrue(cleaned.contains("需要设备数: 2"), cleaned);
        assertTrue(cleaned.contains(">>最小总设备数: 2"), cleaned);
    }
}
