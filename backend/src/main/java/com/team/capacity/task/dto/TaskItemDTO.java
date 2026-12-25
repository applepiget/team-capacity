package com.team.capacity.task.dto;

import lombok.Data;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.Size;
import java.io.Serializable;
import java.math.BigDecimal;

/**
 * 需求项入参（新建 / 编辑 / 导入共用）。
 *
 * <p>{@code itemId} 可空：空表示新增需求项；非空必须属于当前任务，表示更新。
 * 数值区间、0.5 步进、明细精度不在注解里表达，由 TaskWriteService 统一按 2001 校验。</p>
 */
@Data
public class TaskItemDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 需求项 ID（编辑已有需求项时回传） */
    @Size(max = 32, message = "需求项ID不能超过32个字符")
    private String itemId;

    /** 需求项名称（必填） */
    @NotBlank(message = "需求项名称不能为空")
    @Size(max = 200, message = "需求项名称不能超过200个字符")
    private String itemName;

    /** 排序号，空则按列表顺序 */
    private Integer sortNo;

    /** 总工作量（人天），必填，0 ~ 9999.9，0.5 步进 */
    private BigDecimal workload;

    /** 功能工作量（人天） */
    private BigDecimal funcWorkload;

    /** 非功能工作量（人天） */
    private BigDecimal nonFuncWorkload;

    /** 管控工作量（人天） */
    private BigDecimal controlWorkload;

    /** 厂商功能工作量（人天） */
    private BigDecimal vendorFuncWorkload;

    /** 厂商非功能工作量（人天） */
    private BigDecimal vendorNonFuncWorkload;

    /** 分行功能工作量（人天） */
    private BigDecimal branchFuncWorkload;

    /** 分行非功能工作量（人天） */
    private BigDecimal branchNonFuncWorkload;

    /** 功能点数 */
    private BigDecimal functionPoint;

    /** 功能测试工作量（人天） */
    private BigDecimal funcTestWorkload;

    /** 非功能测试工作量（人天） */
    private BigDecimal nonFuncTestWorkload;

    /** 性能测试工作量（人天） */
    private BigDecimal perfTestWorkload;
}
