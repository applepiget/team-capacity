package com.team.capacity.task.vo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.math.BigDecimal;

/**
 * 版本交付统计的一个月桶。
 *
 * <p>三组「数量 + 工作量」并列而不是「列表 + 类型字段」：前端要画三根柱（功能测试版 / 正式版 / 投产），
 * 并列字段让图表配置是静态的（三次 `dataKey` 引用），换成分组列表就得在渲染前再拆一次数组。</p>
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class DeliveryBucketVO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 月份：yyyy-MM */
    private String month;

    /** 功能测试版交付数量 */
    private Integer ftCount;

    /** 功能测试版交付工作量（人天，逐任务两位小数累加） */
    private BigDecimal ftWorkload;

    /** 正式版交付数量 */
    private Integer releaseCount;

    /** 正式版交付工作量 */
    private BigDecimal releaseWorkload;

    /** 投产数量 */
    private Integer prodCount;

    /** 投产工作量 */
    private BigDecimal prodWorkload;
}
