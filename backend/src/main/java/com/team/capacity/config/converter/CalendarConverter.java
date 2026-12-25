package com.team.capacity.config.converter;

import com.team.capacity.config.domain.WorkdayResolver;
import com.team.capacity.config.entity.CalendarDayEntity;
import com.team.capacity.config.vo.CalendarDayVO;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;

/**
 * 日历视图转换：把「某天 + 该天的例外行 + 判定结果」拼成一行视图。
 *
 * <p>判定结果由调用方用 {@link WorkdayResolver} 算好后传入，本类不重复算 ——
 * 转换器里一旦出现第二处判日逻辑，它就会在默认规则变更时被漏掉。</p>
 */
public final class CalendarConverter {

    /** 接口日期格式 */
    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd");

    private CalendarConverter() {
    }

    /**
     * 组装单日视图。
     *
     * @param date       日期，不能为 null
     * @param exception  该日的例外行，无例外传 null（含 spring 之外的写法：调用方传 null 即可）
     * @param isWorkday  判定结果（默认规则 + 例外合并后）
     * @return 单日视图
     */
    public static CalendarDayVO toDayVO(LocalDate date, CalendarDayEntity exception, boolean isWorkday) {
        boolean isException = exception != null;
        int dayType = isWorkday ? WorkdayResolver.DAY_TYPE_WORK : WorkdayResolver.DAY_TYPE_REST;
        String remark = isException ? exception.getRemark() : null;
        return new CalendarDayVO(
                DATE_FORMATTER.format(date),
                date.getDayOfWeek().getValue(),
                isWorkday,
                WorkdayResolver.defaultWorkday(date),
                isException,
                dayType,
                remark);
    }

    /**
     * 日期格式化。
     *
     * @param date 日期
     * @return yyyy-MM-dd；null 原样返回 null
     */
    public static String formatDate(LocalDate date) {
        return date == null ? null : DATE_FORMATTER.format(date);
    }
}
