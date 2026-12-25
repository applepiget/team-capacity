package com.team.capacity.capacity.domain;

import lombok.Getter;

import java.math.BigDecimal;

/**
 * 个人负载结果：均分后属于某个人的负载与占比。
 *
 * <p>{@code loadRatio} 是<b>占个人理论产能的比例</b>（265.2% = 一个人干了 2.65 个人的活），
 * 不是团队的缺口率。两者分母相同（个人产能 vs 团队产能）、含义不同，
 * 字段名必须不同，否则前端会把 189.4% 的占比当成「缺口率 89.4% 还判正常」。</p>
 */
@Getter
public final class PersonAllocation {

    /** 人员 ID */
    private final String personId;

    /** 分摊到的负载人天，1 位 */
    private final BigDecimal workload;

    /** 该人参与（且被分摊到）的任务数 */
    private final int taskCount;

    /** 个人理论产能 = 1 × W × factor，1 位 */
    private final BigDecimal capacity;

    /** 个人缺口 = workload − capacity，1 位 */
    private final BigDecimal gap;

    /** 占个人产能比例（百分数 1 位）；capacity=0 时为 null */
    private final BigDecimal loadRatio;

    /** 个人预警级别 1/2/3 */
    private final int alertLevel;

    /**
     * 构造个人负载结果。
     *
     * @param personId   人员 ID
     * @param workload   负载
     * @param taskCount  任务数
     * @param capacity   个人产能
     * @param gap        个人缺口
     * @param loadRatio  占比，可为 null
     * @param alertLevel 级别
     */
    public PersonAllocation(String personId,
                            BigDecimal workload,
                            int taskCount,
                            BigDecimal capacity,
                            BigDecimal gap,
                            BigDecimal loadRatio,
                            int alertLevel) {
        this.personId = personId;
        this.workload = workload;
        this.taskCount = taskCount;
        this.capacity = capacity;
        this.gap = gap;
        this.loadRatio = loadRatio;
        this.alertLevel = alertLevel;
    }
}
