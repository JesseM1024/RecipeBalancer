package com.jessetech.recipebalancer.core;

import com.jessetech.recipebalancer.core.model.Recipe;
import com.jessetech.recipebalancer.core.model.SolveResult;
import com.jessetech.recipebalancer.core.model.ValueRounding;
import com.jessetech.recipebalancer.core.report.TextReporter;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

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
        Recipe recipe = new Recipe(Map.of("a", 1.0), Map.of("b", 1.0000000000000004), 1.0, "m");
        Map<String, Double> outputs = new LinkedHashMap<>();
        outputs.put("b", 2.0000000000000004);
        Map<String, Double> equipment = new LinkedHashMap<>();
        equipment.put("m", 2.0000000000000004);
        SolveResult result = new SolveResult(List.of(2.0000000000000004), Map.of(), Map.of("a", 2.0),
                outputs, equipment, 2L, Set.of("a"), Map.of(), Map.of(), true, "OK");

        String raw = TextReporter.format(result, List.of(recipe));
        assertTrue(raw.contains("需要设备数: 3"), raw);

        String snapped = TextReporter.formatPerTick(result, List.of(recipe), TOL);
        assertTrue(snapped.contains("设备并行数: 2.000"), snapped);
        assertTrue(snapped.contains("需要设备数: 2"), snapped);
        assertTrue(snapped.contains(">>最小总设备数: 2"), snapped);
    }
}
