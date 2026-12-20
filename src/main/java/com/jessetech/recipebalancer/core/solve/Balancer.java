package com.jessetech.recipebalancer.core.solve;

import com.jessetech.recipebalancer.core.util.J8;

import com.jessetech.recipebalancer.core.bootstrap.PerfectCycleBootstrapper;
import com.jessetech.recipebalancer.core.detect.CyclicDeficitDetector;
import com.jessetech.recipebalancer.core.detect.RawDetector;
import com.jessetech.recipebalancer.core.detect.SeedDetector;
import com.jessetech.recipebalancer.core.matrix.MaterialMatrix;
import com.jessetech.recipebalancer.core.model.Constants;
import com.jessetech.recipebalancer.core.model.Objective;
import com.jessetech.recipebalancer.core.model.Recipe;
import com.jessetech.recipebalancer.core.model.Scenario;
import com.jessetech.recipebalancer.core.model.SolveOptions;
import com.jessetech.recipebalancer.core.model.SolveResult;
import com.jessetech.recipebalancer.core.solve.LpSolver.LpConstraint;
import com.jessetech.recipebalancer.core.solve.LpSolver.LpResult;
import com.jessetech.recipebalancer.core.solve.LpSolver.Relation;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * 求解唯一入口（契约 C3），逐分支对应 Python {@code solver.solve_production}。
 *
 * <p>刻意保留的既有语义：
 * <ul>
 *   <li>P0-A：库存同时加进 b 与 s，在约束与净物流中抵消（"催化剂式"，对结果零影响）；</li>
 *   <li>P0-B：亏损检测使用全量配方列表（含禁用配方）；</li>
 *   <li>P0-C：外部输入 big-M = 1e6，直接写进目标向量；</li>
 *   <li>禁用配方 = 删列（等价 x_j 固定为 0）。</li>
 * </ul>
 */
public final class Balancer {

    /** 反「跳过工序」的最大重解轮数（每轮禁掉一个被买断的中间产物）。 */
    private static final int MAX_EXTERNAL_RETRIES = 4;

    private final LpSolver solver;

    public Balancer(LpSolver solver) {
        this.solver = solver;
    }

    /** item → 生产它的活跃配方索引。 */
    private static Map<String, List<Integer>> producerIndex(List<Recipe> recipes,
                                                            List<Integer> activeRecipes) {
        Map<String, List<Integer>> producers = new LinkedHashMap<>();
        for (int recipeIndex : activeRecipes) {
            for (String product : recipes.get(recipeIndex).productList().keySet()) {
                producers.computeIfAbsent(product, key -> new ArrayList<>()).add(recipeIndex);
            }
        }
        return producers;
    }

    /**
     * 被外部购买、但它的所有生产配方在解里都停摆的物料。
     *
     * <p>这类采购等于「整道工序被买断」：中间产物本该自己造，却直接买进来。
     * 用户显式列进无限外部供应物质的物品不算（那是用户主动要求的）。
     */
    private static Set<String> bypassedExternals(Map<String, Double> externalInputs,
                                                 Map<String, List<Integer>> producers,
                                                 double[] rates,
                                                 Set<String> userRaw) {
        Set<String> bypassed = new LinkedHashSet<>();
        for (String item : externalInputs.keySet()) {
            if (userRaw.contains(item)) {
                continue;
            }
            List<Integer> makers = producers.get(item);
            if (makers == null || makers.isEmpty()) {
                continue;
            }
            boolean anyRunning = false;
            for (int recipeIndex : makers) {
                if (rates[recipeIndex] > Constants.EPS_RATE) {
                    anyRunning = true;
                    break;
                }
            }
            if (!anyRunning) {
                bypassed.add(item);
            }
        }
        return bypassed;
    }

    private static Map<String, Double> collectExternal(List<String> externalItems,
                                                       double[] values) {
        Map<String, Double> collected = new LinkedHashMap<>();
        for (int index = 0; index < externalItems.size(); index++) {
            if (values[index] > Constants.EPS_FLOW) {
                collected.put(externalItems.get(index), values[index]);
            }
        }
        return collected;
    }

    /** 默认后端（commons-math3）入口。 */
    public static SolveResult solve(Scenario scenario) {
        return new Balancer(new CommonsMath3LpSolver()).solveScenario(scenario);
    }

    public SolveResult solveScenario(Scenario scenario) {
        List<Recipe> recipes = scenario.recipes();
        SolveOptions options = scenario.options();

        Set<String> userRaw = new LinkedHashSet<>(options.rawMaterials());
        Map<String, Double> userInventory = new LinkedHashMap<>(options.initialInventory());
        Set<Integer> disabled = options.disabledRecipes();

        // ---- 第 1 遍：初始物品与矩阵 ----
        List<String> items = MaterialMatrix.collectItems(recipes, scenario.targetProducts(), userInventory);
        MaterialMatrix matrix = MaterialMatrix.build(recipes, items);

        // ---- 自动检测原料 / 自增殖种子 ----
        Set<String> inferredRaw = options.autoDetectRaw() ? RawDetector.detect(matrix) : J8.set();
        Map<String, Double> inferredSeed = options.autoDetectSeed()
                ? SeedDetector.detect(recipes) : J8.map();

        // ---- 库存 = 种子 ∪ 用户库存；目标 += 库存（P0-A：与 s 抵消）----
        Map<String, Double> inventory = new LinkedHashMap<>(inferredSeed);
        inventory.putAll(userInventory);

        Map<String, Double> effectiveTarget = new LinkedHashMap<>(scenario.targetProducts());
        for (Map.Entry<String, Double> entry : inventory.entrySet()) {
            effectiveTarget.merge(entry.getKey(), entry.getValue(), Double::sum);
        }

        // ---- 第 2 遍：种子可能引入新物品 ----
        items = MaterialMatrix.collectItems(recipes, effectiveTarget, inventory);
        matrix = MaterialMatrix.build(recipes, items);

        // ---- 循环亏损检测（P0-B：全量配方，不感知 disabled）----
        CyclicDeficitDetector.Cycles cycles = CyclicDeficitDetector.detectCycles(
                recipes, options.allowedExternalCycInputs(), solver);
        Set<String> deficits = cycles.deficits();

        // ---- 外部输入白名单 = 用户原料 ∪ 自动原料 ∪ 循环亏损 − 目标产物 ----
        Set<String> allowedExternal = new LinkedHashSet<>();
        allowedExternal.addAll(userRaw);
        allowedExternal.addAll(inferredRaw);
        allowedExternal.addAll(deficits);
        allowedExternal.removeAll(scenario.targetProducts().keySet());

        double[] b = matrix.targetVector(effectiveTarget);
        double[] s = matrix.inventoryVector(inventory);

        // ---- LP 装配：变量 = 未被禁用的配方列 + 外部输入列 ----
        List<Integer> activeRecipes = new ArrayList<>();
        for (int index = 0; index < recipes.size(); index++) {
            if (!disabled.contains(index)) {
                activeRecipes.add(index);
            }
        }
        double[][] a = matrix.matrix();
        int externalOffset = activeRecipes.size();

        // 反「跳过工序」机制：若某个外部输入让它的生产配方在解里完全停摆（等于整道工序被买断），
        // 就禁止直接买它、改为允许买它的**原料**再重解，逼解把中间产物自己造出来。
        // 注意：这是对 Python 参考实现的有意偏离（那边会为了少开机器而直接买中间产物）。
        Map<String, List<Integer>> producers = producerIndex(recipes, activeRecipes);
        // 外部输入候选只保留矩阵内物品：原料表里可能残留从未出现在任何配方/目标/库存中的
        // 物品（先填原料再录配方，或删掉所有用到它的配方）。这类物品在矩阵里没有行，对求解
        // 零影响；若仍给它建外部输入列，净物流阶段 itemIndex().get(物品) 会返回 null。
        Set<String> knownItems = matrix.itemIndex().keySet();
        Set<String> banned = new LinkedHashSet<>();
        Set<String> extraAllowed = new LinkedHashSet<>();
        double[] rates = new double[recipes.size()];
        List<String> externalItems = J8.list();
        double[] externalValues = new double[0];
        Map<String, Double> externalInputs = new LinkedHashMap<>();
        boolean solved = false;
        for (int attempt = 0; attempt <= MAX_EXTERNAL_RETRIES; attempt++) {
            Set<String> candidates = new LinkedHashSet<>(allowedExternal);
            candidates.addAll(extraAllowed);
            candidates.removeAll(banned);
            candidates.retainAll(knownItems);
            externalItems = new ArrayList<>(new TreeSet<>(candidates));
            int variableCount = activeRecipes.size() + externalItems.size();

            double[] objective = new double[variableCount];
            for (int column = 0; column < activeRecipes.size(); column++) {
                Recipe recipe = recipes.get(activeRecipes.get(column));
                objective[column] = options.objective() == Objective.MACHINE ? recipe.time() : 1.0;
            }
            for (int index = 0; index < externalItems.size(); index++) {
                objective[activeRecipes.size() + index] = Constants.EXTERNAL_PENALTY;
            }

            Map<String, Integer> externalColumn = new LinkedHashMap<>();
            for (int index = 0; index < externalItems.size(); index++) {
                externalColumn.put(externalItems.get(index), index);
            }

            List<LpConstraint> constraints = new ArrayList<>(items.size());
            for (int row = 0; row < items.size(); row++) {
                double[] coefficients = new double[variableCount];
                for (int column = 0; column < activeRecipes.size(); column++) {
                    coefficients[column] = -a[row][activeRecipes.get(column)];
                }
                Integer externalIndex = externalColumn.get(items.get(row));
                if (externalIndex != null) {
                    coefficients[externalOffset + externalIndex] = -1.0;
                }
                constraints.add(new LpConstraint(coefficients, Relation.LE, s[row] - b[row]));
            }

            LpResult result = solver.minimize(objective, constraints);
            if (!result.success()) {
                if (!solved) {
                    return failure(inferredRaw, inferredSeed, cycles, result.message());
                }
                // 禁掉某些外部输入后不可行：沿用上一次可行的解
                break;
            }

            // ---- 解析：展开被删掉的禁用列 ----
            double[] candidateRates = new double[recipes.size()];
            for (int column = 0; column < activeRecipes.size(); column++) {
                candidateRates[activeRecipes.get(column)] = result.point()[column];
            }
            List<String> candidateItems = externalItems;
            double[] candidateValues = new double[candidateItems.size()];
            for (int index = 0; index < candidateItems.size(); index++) {
                candidateValues[index] = result.point()[externalOffset + index];
            }

            rates = candidateRates;
            externalItems = candidateItems;
            externalValues = candidateValues;
            externalInputs = collectExternal(candidateItems, candidateValues);
            solved = true;

            Set<String> bypassed = bypassedExternals(externalInputs, producers, rates, userRaw);
            if (bypassed.isEmpty() || attempt == MAX_EXTERNAL_RETRIES) {
                break;
            }
            for (String item : bypassed) {
                banned.add(item);
                List<Integer> maker = producers.get(item);
                if (maker == null) {
                    continue;
                }
                for (int recipeIndex : maker) {
                    extraAllowed.addAll(recipes.get(recipeIndex).sourceList().keySet());
                }
            }
        }

        // ---- 完美循环启动投料（可选；只依赖活跃配方 + 外部输入）----
        Map<String, Double> bootstrap = J8.map();
        if (options.autoBootstrap()) {
            bootstrap = PerfectCycleBootstrapper.detect(recipes, boxed(rates), externalInputs.keySet());
        }

        // ---- 净物流：net = A·x + s + ext − b ----
        double[] externalVector = new double[items.size()];
        for (int index = 0; index < externalItems.size(); index++) {
            externalVector[matrix.itemIndex().get(externalItems.get(index))] = externalValues[index];
        }
        Map<String, Double> netFlow = new LinkedHashMap<>();
        Map<String, Double> finalOutputs = new LinkedHashMap<>();
        for (int row = 0; row < items.size(); row++) {
            // 与 numpy 的 A @ x + s + ext - b 保持同一累加顺序
            double net = 0.0;
            for (int column = 0; column < recipes.size(); column++) {
                net += a[row][column] * rates[column];
            }
            net += s[row];
            net += externalVector[row];
            net -= b[row];
            if (Math.abs(net) < Constants.EPS_FLOW) {
                continue;
            }
            String item = items.get(row);
            netFlow.put(item, net);
            if (net > 0) {
                finalOutputs.put(item, net);
            }
        }

        // ---- 设备统计：同设备类型共享口径 sum_e ceil(usage_e) ----
        Map<String, Double> equipmentUsage = new LinkedHashMap<>();
        for (int index = 0; index < recipes.size(); index++) {
            if (rates[index] < Constants.EPS_RATE) {
                continue;
            }
            Recipe recipe = recipes.get(index);
            equipmentUsage.merge(recipe.equType(), rates[index] * recipe.time(), Double::sum);
        }
        long totalMachineCount = 0L;
        for (double usage : equipmentUsage.values()) {
            totalMachineCount = saturatedAdd(totalMachineCount, ceilToLong(usage));
        }

        return new SolveResult(boxed(rates), netFlow, externalInputs, finalOutputs,
                equipmentUsage, totalMachineCount, inferredRaw, inferredSeed, bootstrap,
                cycles.deficits(), cycles.cycles(), true, "OK");
    }

    private static SolveResult failure(Set<String> inferredRaw,
                                       Map<String, Double> inferredSeed,
                                       CyclicDeficitDetector.Cycles cycles,
                                       String message) {
        return new SolveResult(J8.list(), J8.map(), J8.map(), J8.map(), J8.map(), 0,
                inferredRaw, inferredSeed, J8.map(),
                cycles.deficits(), cycles.cycles(), false, message);
    }

    /** 双精度并行数向上取整为长整形；超出范围时饱和，避免回绕。 */
    private static long ceilToLong(double value) {
        if (!Double.isFinite(value)) {
            return Long.MAX_VALUE;
        }
        return (long) Math.ceil(value);
    }

    private static long saturatedAdd(long a, long b) {
        if (b > 0 && a > Long.MAX_VALUE - b) {
            return Long.MAX_VALUE;
        }
        return a + b;
    }

    private static List<Double> boxed(double[] values) {
        List<Double> boxed = new ArrayList<>(values.length);
        for (double value : values) {
            boxed.add(value);
        }
        return boxed;
    }
}
