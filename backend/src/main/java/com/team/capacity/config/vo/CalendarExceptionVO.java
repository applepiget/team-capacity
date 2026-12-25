package com.team.capacity.config.vo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

/**
 * 日历例外日视图（M-06 备份用）。
 *
 * <p>与 {@link CalendarDayVO} 的区别：那个是「某一天的判定结果」（含星期、默认规则合并结果），
 * 只对某个月的整月网格有意义；这里是<b>例外行本身</b>，用于导出备份，无需任何推导字段。</p>
 *
 * <p>为什么不复用 {@code CalendarDayEntity}：实体带 setter 与审计字段，
 * 跨模块直接返回实体等于把表的形状变成接口契约，改列就破坏调用方。</p>
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class CalendarExceptionVO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 日期，yyyy-MM-dd */
    private String calendarDate;

    /** 例外类型：1 工作日 / 2 休息日 */
    private Integer dayType;

    /** 备注，可为 null */
    private String remark;
}
