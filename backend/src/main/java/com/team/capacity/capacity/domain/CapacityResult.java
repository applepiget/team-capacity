package com.team.capacity.capacity.domain;

import lombok.Getter;

import java.math.BigDecimal;
import java.util.List;

/**
 * 区间核算结果：五个对外数值 + 明细 + 定级，全部来自同一次计算。
 *
 * <p>明细与汇总放在同一个对象里，是为了让「明细加总 = 汇总值」（AC-10）成为
 * <b>结构上的保证</b>而不是两处各算一遍的巧合。</p>
 */
@Getter
public final class CapacityResult {

    /** 计入核算的任务明细，按入参顺序 */
    private final List<AllocatedTask> rows;

    /** 已排期工作量 = Σ 明细 allocated，1 位 */
    private final BigDecimal workload;

    /** 理论产能 = P × W × factor，1 位 */
    private final BigDecimal capacity;

    /** 缺口 = workload − capacity，1 位；正 = 超载 */
    private final BigDecimal gap;

    /** 缺口率 = gap ÷ capacity × 100，百分数 1 位；capacity=0 时为 null */
    private final BigDecimal gapRatio;

    /** 预警级别 1/2/3 */
    private final int alertLevel;

    /**
     * 构造核算结果。
     *
     * @param rows       明细
     * @param workload   已排期工作量
     * @param capacity   理论产能
     * @param gap        缺口
     * @param gapRatio   缺口率，可为 null
     * @param alertLevel 预警级别
     */
    public CapacityResult(List<AllocatedTask> rows,
                          BigDecimal workload,
                          BigDecimal capacity,
                          BigDecimal gap,
                          BigDecimal gapRatio,
                          int alertLevel) {
        this.rows = rows;
        this.workload = workload;
        this.capacity = capacity;
        this.gap = gap;
        this.gapRatio = gapRatio;
        this.alertLevel = alertLevel;
    }
}
