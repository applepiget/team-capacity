package com.team.capacity.capacity.domain;

import com.team.capacity.task.vo.TaskSliceVO;
import lombok.Getter;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * 核算入参：一次区间核算需要的全部输入，不可变。
 *
 * <p>把「人数 / 工作日数 / 系数 / 状态集合 / 任务」打成一个对象，好处是
 * {@code CapacityCalculator.summarize()} 只需一个参数，且单测构造基准场景（AC-1）
 * 不必 Mock 任何服务 —— 只要拼出这个对象，就能断言 150.3 / 132.0 / 18.3 / 13.9。</p>
 */
@Getter
public final class CapacityInput {

    /** 区间开始（含） */
    private final LocalDate startDate;

    /** 区间结束（含） */
    private final LocalDate endDate;

    /** 计产能人数 P */
    private final int capacityPersonCount;

    /** 区间工作日数 W */
    private final int workdayCount;

    /** 饱和度系数 */
    private final BigDecimal saturationFactor;

    /** 已投产是否移出已排期：1 移出 / 0 保留（原样回传前端脚注） */
    private final int onlineExcluded;

    /** 本次实际计入的状态码集合（从 TaskStatusEnum.scheduled 派生） */
    private final List<Integer> includedStatus;

    /** 区间任务切片 */
    private final List<TaskSliceVO> tasks;

    /**
     * 构造核算入参。
     *
     * @param startDate           区间开始
     * @param endDate             区间结束
     * @param capacityPersonCount 计产能人数
     * @param workdayCount        区间工作日数
     * @param saturationFactor    饱和度系数
     * @param onlineExcluded      已投产是否移出已排期
     * @param includedStatus      实际计入的状态码
     * @param tasks               区间任务切片
     */
    public CapacityInput(LocalDate startDate,
                         LocalDate endDate,
                         int capacityPersonCount,
                         int workdayCount,
                         BigDecimal saturationFactor,
                         int onlineExcluded,
                         List<Integer> includedStatus,
                         List<TaskSliceVO> tasks) {
        this.startDate = startDate;
        this.endDate = endDate;
        this.capacityPersonCount = capacityPersonCount;
        this.workdayCount = workdayCount;
        this.saturationFactor = saturationFactor;
        this.onlineExcluded = onlineExcluded;
        this.includedStatus = includedStatus == null ? null : java.util.Collections.unmodifiableList(includedStatus);
        this.tasks = tasks == null ? null : java.util.Collections.unmodifiableList(tasks);
    }
}
