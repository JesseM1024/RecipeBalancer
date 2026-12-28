package com.jessetech.recipebalancer.core.model;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;

/**
 * 显示层浮点误差清理：LP 用 double 求解，结果常带二进制浮点噪声
 * （如 {@code 2.0000000000000004}、{@code 0.1234200000000012}）。
 *
 * <p>展示前把数值按十进制「有效数字」重新舍入，保留前 N 位有效数字，
 * 把更低位上的浮点噪声抹掉，例如 {@code 0.1234200000000012 -> 0.12342}、
 * {@code 2.0000000000000004 -> 2.0}。这样不会出现被 {@code ceil} 放大成多一台设备，
 * 也不会有「整数的取整」这种容易误解的语义。
 *
 * <p>只影响显示与按显示口径统计的台数，不回写求解结果。
 */
public final class FloatError {

    /** 默认保留的有效数字位数（9 位足以覆盖界面显示精度，同时消掉 double 尾部噪声）。 */
    public static final int DEFAULT_SIGNIFICANT_DIGITS = 9;

    private FloatError() {
    }

    /**
     * 按有效数字位数清理浮点噪声。
     *
     * @param significantDigits 保留的有效数字位数；&lt;= 0 或非有限数原样返回
     */
    public static double clean(double value, int significantDigits) {
        if (significantDigits <= 0 || significantDigits >= 16 || !Double.isFinite(value)) {
            return value;
        }
        if (value == 0.0) {
            return 0.0;
        }
        return BigDecimal.valueOf(value)
                .round(new MathContext(significantDigits, RoundingMode.HALF_UP))
                .doubleValue();
    }
}
