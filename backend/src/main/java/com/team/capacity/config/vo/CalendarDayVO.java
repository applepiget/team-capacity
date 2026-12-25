package com.team.capacity.config.vo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

/**
 * 单日日历视图：<b>判定结果</b>，不是原始例外行。
 *
 * <p>{@code isWorkday} / {@code dayType} 都是「默认规则 + 例外」合并后的结果，
 * 前端直接拿来上色，不得再用 {@code new Date()} 推算周几 —— 那个推算是判日口径的第二次实现。</p>
 *
 * <p>字段用包装类型 {@code Boolean} 而不是 {@code boolean}：Lombok 对原始 boolean 的
 * {@code isWorkday} 字段会生成 {@code isWorkday()} 方法，FastJSON 据此推出的属性名是
 * {@code workday}，与契约里的 {@code isWorkday} 对不上；用包装类型则生成
 * {@code getIsWorkday()}，属性名正确。这类差异不会报错，只会让前端拿到 undefined。</p>
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class CalendarDayVO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 日期，yyyy-MM-dd */
    private String calendarDate;

    /** 星期：1=周一 … 7=周日（ISO 口径） */
    private Integer dayOfWeek;

    /** 是否工作日（合并后的判定结果） */
    private Boolean isWorkday;

    /**
     * 若当天<b>没有例外</b>时的判定结果，即默认规则（周一至周五上班）。
     *
     * <p>为什么必须返回它：日历格点选支持「回到默认」，而「默认」是什么颜色，
     * 只在服务端知道。少了这个字段，前端就只能用 {@code dayOfWeek} 自己推
     * 「周一至周五算上班」，等于把判日口径复制到浏览器 —— 改默认规则时必然漏改前端。</p>
     */
    private Boolean defaultWorkday;

    /** 是否来自例外表 */
    private Boolean isException;

    /** 1 工作 / 2 休息（合并后的结果，不是原始例外值） */
    private Integer dayType;

    /** 例外备注，无则 null */
    private String remark;
}
