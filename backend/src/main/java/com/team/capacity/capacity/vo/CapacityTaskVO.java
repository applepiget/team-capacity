package com.team.capacity.capacity.vo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.math.BigDecimal;

/**
 * 明细行：一个任务在本区间的归属。
 *
 * <p>{@code allocated} 之和严格等于汇总的 {@code workload} —— 两者来自同一个
 * {@code AllocatedTask.getAllocated()}，不是两处各算一遍。</p>
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class CapacityTaskVO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 任务 ID */
    private String taskId;

    /** 任务编号 */
    private String taskNo;

    /** 任务名称 */
    private String taskName;

    /** 状态码 */
    private Integer status;

    /** 状态文案 */
    private String statusDesc;

    /** 任务计划工作量（人天） */
    private BigDecimal workload;

    /** 计划开始日期，yyyy-MM-dd */
    private String planStartDate;

    /** 计划结束日期，yyyy-MM-dd */
    private String planEndDate;

    /** 完整计划天数（展示参考） */
    private Integer planDays;

    /** 投产日期 yyyy-MM-dd（归属本区间的判定依据） */
    private String prodDate;

    /** 归属人天（按投产日期整笔计入，等于任务工作量） */
    private BigDecimal allocated;
}
