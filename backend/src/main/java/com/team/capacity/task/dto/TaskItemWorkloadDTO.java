package com.team.capacity.task.dto;

import lombok.Data;

import javax.validation.constraints.NotBlank;
import java.io.Serializable;
import java.math.BigDecimal;

/**
 * 需求项工作量调整行（成员改工作量入口使用）。
 */
@Data
public class TaskItemWorkloadDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 需求项 ID */
    @NotBlank(message = "需求项ID不能为空")
    private String itemId;

    /** 需求项新的总工作量（人天），0 ~ 9999.9，0.5 步进 */
    private BigDecimal workload;
}
