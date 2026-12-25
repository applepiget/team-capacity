package com.team.capacity.capacity.domain;

import com.team.capacity.task.vo.TaskSliceVO;
import lombok.Getter;

import java.math.BigDecimal;

/**
 * 单个任务在核算区间内的归属结果：值对象，不再改动。
 *
 * <p>归属口径：任务工作量<b>整笔</b>计入投产日期所在区间（不按天数摊分）。
 * {@code planDays} 仅保留供明细展示「计划跨度」；{@code counted} 表示投产日期是否命中本区间。</p>
 */
@Getter
public final class AllocatedTask {

    /** 任务切片 */
    private final TaskSliceVO task;

    /** 任务的完整计划天数（仅展示参考；计划区间缺失/倒置时为 0） */
    private final int planDays;

    /** 是否计入本区间（投产日期落在 [start, end] 内） */
    private final boolean counted;

    /** 归属人天：计入时等于完整工作量（开发工作量），否则 0.0，1 位小数 */
    private final BigDecimal allocated;

    /**
     * 构造归属结果。
     *
     * @param task      任务切片
     * @param planDays  完整计划天数
     * @param counted   是否计入本区间
     * @param allocated 归属人天
     */
    public AllocatedTask(TaskSliceVO task, int planDays, boolean counted, BigDecimal allocated) {
        this.task = task;
        this.planDays = planDays;
        this.counted = counted;
        this.allocated = allocated;
    }
}
