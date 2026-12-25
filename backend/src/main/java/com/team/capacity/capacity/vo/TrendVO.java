package com.team.capacity.capacity.vo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.util.List;

/**
 * 月度趋势视图（API-14）：{@code items} 长度严格等于 {@code months}，无数据的月份也给一条 0 值记录。
 *
 * <p>不留空洞是因为：折线图遇到缺月会断，而「那个月真的一天没排」恰恰是有意义的结论。
 * 让「0」与「没有数据」在接口层就分开，前端就不需要再补空。</p>
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class TrendVO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 月份数 */
    private Integer months;

    /** 按月升序的趋势点 */
    private List<TrendPointVO> items;
}
