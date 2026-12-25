package com.team.capacity.task.vo;

import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;

/**
 * 需求项视图：任务详情中展示需求项清单及各自工作量。
 */
@Data
public class TaskItemVO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 需求项 ID */
    private String itemId;

    /** 需求项名称 */
    private String itemName;

    /** 展示顺序 */
    private Integer sortNo;

    /** 总工作量（人天） */
    private BigDecimal workload;

    /** 开发工作量（人天）= 功能 + 非功能 + 管控（null 按 0，1 位小数） */
    private BigDecimal devWorkload;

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
