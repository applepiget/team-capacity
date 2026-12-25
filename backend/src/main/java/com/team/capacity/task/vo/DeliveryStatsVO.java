package com.team.capacity.task.vo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.util.List;

/**
 * 版本交付统计视图。
 *
 * <p>{@code buckets} 固定 12 条（1–12 月，无数据补 0）：图表类目轴不能随数据伸缩，
 * 缺月会让 1 月与 4 月在折线上直接相连，把两个月的空档抹平。</p>
 *
 * <p>{@code totalXxxCount} 是桶外汇总，与桶内数字同一次遍历产生，
 * 不返回的话前端为了写「全年交付 5 个版本」得先对桶求和 —— 那就是重算。</p>
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class DeliveryStatsVO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 统计年份 */
    private Integer year;

    /** 全年功能测试版交付数 */
    private Integer totalFtCount;

    /** 全年正式版交付数 */
    private Integer totalReleaseCount;

    /** 全年投产数 */
    private Integer totalProdCount;

    /** 12 个月桶，按月份升序 */
    private List<DeliveryBucketVO> buckets;
}
