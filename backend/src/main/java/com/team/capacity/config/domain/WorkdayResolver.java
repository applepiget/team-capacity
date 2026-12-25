package com.team.capacity.config.domain;

import com.team.capacity.common.exception.BizException;
import com.team.capacity.common.exception.ErrorCode;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.Map;

/**
 * 判日算法：默认规则（周一至周五上班）+ 例外日覆盖 → 单日/区间工作日数。
 *
 * <p><b>本类是「某天算不算工作日」的唯一实现处。</b>任何模块（M-03 核算、M-02 临近提醒、
 * 前端日历渲染）都必须调用这里，不得自行用 {@code date.getDayOfWeek()} 复算 ——
 * 复算的地方一旦多一处，默认规则变更就会漏改，且漏改不报错、只让产能数字悄悄错掉。</p>
 *
 * <p>三个刻意的取舍：</p>
 * <ol>
 *   <li><b>例外优先于默认规则</b>：调休把周六变上班、节假日把周三变休息，都是覆盖，不是叠加。</li>
 *   <li><b>不引节假日库</b>：中国法定节假日含调休，每年由政府公布，任何硬编码库都要随年份升级；
 *       本项目由系统管理员在 {@code /config} 维护（方案 L-01 已登记该维护成本）。</li>
 *   <li><b>不用「周数 × 5 + 余数」的算术捷径</b>：错误率高于循环，且无法叠加例外日；
 *       单次区间 ≤366 天的循环是微秒级，没有优化的必要。</li>
 * </ol>
 */
public final class WorkdayResolver {

    /** 例外类型：工作日（调休上班） */
    public static final int DAY_TYPE_WORK = 1;

    /** 例外类型：休息日（节假日） */
    public static final int DAY_TYPE_REST = 2;

    /** 例外类型：删除例外、回到默认规则（只出现在入参，不落库） */
    public static final int DAY_TYPE_DEFAULT = 0;

    private WorkdayResolver() {
    }

    /**
     * 默认规则：周一至周五上班，周六周日休息。
     *
     * @param date 日期，不能为 null
     * @return true 表示默认工作日
     */
    public static boolean defaultWorkday(LocalDate date) {
        if (date == null) {
            throw new BizException(ErrorCode.PARAM_INVALID, "日期不能为空");
        }
        DayOfWeek week = date.getDayOfWeek();
        return week != DayOfWeek.SATURDAY && week != DayOfWeek.SUNDAY;
    }

    /**
     * 单日是否工作日：例外优先，无例外走默认规则。
     *
     * @param date       日期，不能为 null
     * @param exceptions 例外日映射，key=日期，value=例外类型（1 上班 / 2 休息）；可为 null 或空
     * @return true 表示工作日
     */
    public static boolean isWorkday(LocalDate date, Map<LocalDate, Integer> exceptions) {
        if (date == null) {
            throw new BizException(ErrorCode.PARAM_INVALID, "日期不能为空");
        }
        Integer exceptionType = exceptions == null ? null : exceptions.get(date);
        if (exceptionType != null) {
            // 例外优先：只有显式标为「工作日」才算上班，其余一律按休息处理
            return exceptionType == DAY_TYPE_WORK;
        }
        return defaultWorkday(date);
    }

    /**
     * 区间工作日数，左闭右闭。
     *
     * @param start      区间开始日期（含），不能为 null
     * @param end        区间结束日期（含），不能为 null
     * @param exceptions 例外日映射，可为 null
     * @return 工作日数；区间只差一天时返回 0 或 1
     */
    public static int countWorkdays(LocalDate start, LocalDate end, Map<LocalDate, Integer> exceptions) {
        if (start == null || end == null) {
            throw new BizException(ErrorCode.PARAM_INVALID, "统计区间的开始与结束日期都不能为空");
        }
        if (end.isBefore(start)) {
            throw new BizException(ErrorCode.RANGE_INVALID, "统计区间不合法：结束日期不能早于开始日期");
        }
        int workdays = 0;
        for (LocalDate cursor = start; !cursor.isAfter(end); cursor = cursor.plusDays(1)) {
            if (isWorkday(cursor, exceptions)) {
                workdays++;
            }
        }
        return workdays;
    }
}
