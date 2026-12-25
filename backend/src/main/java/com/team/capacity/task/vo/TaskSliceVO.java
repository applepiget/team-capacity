package com.team.capacity.task.vo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * 任务区间切片：M-03 产能核算的唯一取数形状。
 *
 * <p>比 01 §5.8 的约定多给 {@code taskNo / taskName / statusDesc} 三列：
 * 明细表要让人能对上号（只给 ID 无法核对），且这三列<b>不是拆分结果</b>，
 * 不违反「区间归属拆分只在 M-03」的边界约定。</p>
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class TaskSliceVO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 任务 ID */
    private String taskId;

    /** 任务编号，明细表首列 */
    private String taskNo;

    /** 任务名称 */
    private String taskName;

    /** 计划工作量（人天） */
    private BigDecimal workload;

    /** 计划开始日期 */
    private LocalDate planStartDate;

    /** 计划结束日期 */
    private LocalDate planEndDate;

    /** 投产日期（产能归属依据：工作量整笔计入投产日期所在区间） */
    private LocalDate prodDate;

    /** 状态码 */
    private Integer status;

    /** 状态文案 */
    private String statusDesc;
}
