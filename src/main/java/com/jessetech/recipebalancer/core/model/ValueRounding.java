package com.jessetech.recipebalancer.core.model;

/**
 * 显示层数值取整：LP 用 double 求解，结果常带 1e-12 级误差（如 2.0000000000000004）。
 * 展示前把与整数距离不超过阈值的数值黏附到该整数，避免出现「2.0000000000000004」
 * 或被 ceil 放大成多一台设备。
 *
 * <p>只影响显示与按显示口径统计的台数，不回写求解结果。
 */
public final class ValueRounding {

    /** 默认黏附阈值：与整数的绝对距离不超过该值即视为该整数。 */
    public static final double DEFAULT_TOLERANCE = 1.0E-10;

    private ValueRounding() {
    }

    /** 阈值 &lt;= 0 或数值非有限时原样返回；否则贴近整数时返回该整数。 */
    public static double snap(double value, double tolerance) {
        if (tolerance <= 0.0 || !Double.isFinite(value)) {
            return value;
        }
        double rounded = Math.rint(value);
        return Math.abs(value - rounded) <= tolerance ? rounded : value;
    }
}
