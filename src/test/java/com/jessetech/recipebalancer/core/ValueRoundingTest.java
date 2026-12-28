package com.jessetech.recipebalancer.core;

import com.jessetech.recipebalancer.core.model.Recipe;
import com.jessetech.recipebalancer.core.model.SolveResult;
import com.jessetech.recipebalancer.core.model.ValueRounding;
import com.jessetech.recipebalancer.core.report.TextReporter;
import com.jessetech.recipebalancer.core.util.J8;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 显示取整黏附：阈值内贴近整数，阈值外保持原值。 */
class ValueRoundingTest {

    private static final double TOL = 1.0E-10;

    @Test
    void snapsOnlyWithinTolerance() {
        assertEquals(2.0, ValueRounding.snap(2.00000000001, TOL), 0.0);
        assertEquals(2.0, ValueRounding.snap(1.99999999999, TOL), 0.0);
        assertEquals(3.0, ValueRounding.snap(3.00000000009, TOL), 0.0);
        assertEquals(2.001, ValueRounding.snap(2.001, TOL), 0.0);
        assertEquals(2.00000000001, ValueRounding.snap(2.00000000001, 0.0), 0.0);
    }

    @Test
    void reportSnapFixesCeilAndFlows() {
        // 并行数 2.0000000000000004：关闭取整时 ceil 会放大成 3 台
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

        String snapped = TextReporter.formatPerTick(result, J8.list(recipe), TOL);
        assertTrue(snapped.contains("设备并行数: 2.000"), snapped);
        assertTrue(snapped.contains("需要设备数: 2"), snapped);
        assertTrue(snapped.contains(">>最小总设备数: 2"), snapped);
    }
}
