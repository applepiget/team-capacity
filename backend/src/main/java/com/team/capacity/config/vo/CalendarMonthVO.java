package com.team.capacity.config.vo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.util.List;

/**
 * 整月日历视图：<b>整月铺平返回</b>，一天一行，共当月天数行。
 *
 * <p>为什么不只返回例外日：日历格子的颜色取决于「那天是不是工作日」，
 * 而这个判定有「默认规则 + 例外」两层。只返回例外，前端就得自己实现周几判断，
 * 等于把判日口径复制到浏览器 —— 两处实现迟早不一致，且改默认规则时一定漏改前端。
 * 31 行约 2KB，远小于一次口径分裂的代价。</p>
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class CalendarMonthVO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 年 */
    private Integer year;

    /** 月 */
    private Integer month;

    /** 当月工作日数（由服务端按例外合并后统计，前端不得用 当月天数-休息 反推） */
    private Integer workdayCount;

    /** 当月休息日数 */
    private Integer restDayCount;

    /** 当月每一天，按日期升序 */
    private List<CalendarDayVO> days;
}
