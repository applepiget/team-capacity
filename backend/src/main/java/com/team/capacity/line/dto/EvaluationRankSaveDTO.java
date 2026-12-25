package com.team.capacity.line.dto;

import lombok.Data;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

/**
 * 主观评价成员排名保存入参：年度 + 周期 + 全部参评成员名次（允许并列）。
 */
@Data
public class EvaluationRankSaveDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 统计年度（缺省当前自然年） */
    private Integer year;

    /** 周期粒度：YEAR（默认）/ QUARTER / MONTH */
    private String periodType;

    /** 期号：季度 1~4 / 月份 1~12；年度忽略 */
    private Integer periodNo;

    /** 全部参评成员的排名（必须恰好覆盖当前全部参评成员） */
    private List<Item> items = new ArrayList<>();

    /** 单个成员的名次 */
    @Data
    public static class Item implements Serializable {

        private static final long serialVersionUID = 1L;

        /** 人员 ID */
        private String personId;

        /** 名次（1~参评人数，允许并列） */
        private Integer rankNo;
    }
}
