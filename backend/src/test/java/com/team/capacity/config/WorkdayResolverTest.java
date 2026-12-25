package com.team.capacity.config;

import com.team.capacity.config.domain.WorkdayResolver;
import com.team.capacity.common.exception.BizException;
import com.team.capacity.common.exception.ErrorCode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 判日单测：对应方案 U-01~U-09，覆盖 R-06 / R-07 与「例外优先于默认规则」。
 *
 * <p>基准日期用 2026 年 3 月：该月共 31 天、首日是周日，自然工作日恰为 22 天，
 * 与 M-03 产能核算样例的基准一致，改测试数据会让两个模块的数字对不上。</p>
 */
@DisplayName("M-04 判日算法")
class WorkdayResolverTest {

    private static final LocalDate SATURDAY = LocalDate.of(2026, 3, 7);

    private static final LocalDate THURSDAY = LocalDate.of(2026, 3, 5);

    private static Map<LocalDate, Integer> exceptionMap(Object... pairs) {
        Map<LocalDate, Integer> map = new HashMap<>();
        for (int i = 0; i < pairs.length; i += 2) {
            map.put((LocalDate) pairs[i], (Integer) pairs[i + 1]);
        }
        return map;
    }

    @Test
    @DisplayName("U-01 2026-03-01 周日无例外 → 休息")
    void shouldTreatSundayAsRest() {
        assertFalse(WorkdayResolver.isWorkday(LocalDate.of(2026, 3, 1), Collections.emptyMap()));
    }

    @Test
    @DisplayName("U-02 2026-03-02 周一无例外 → 上班")
    void shouldTreatMondayAsWorkday() {
        assertTrue(WorkdayResolver.isWorkday(LocalDate.of(2026, 3, 2), Collections.emptyMap()));
    }

    @Test
    @DisplayName("U-03 2026-03-07 周六标 day_type=1 → 调休上班（例外覆盖默认）")
    void shouldTreatSaturdayAsWorkdayWhenExceptionWork() {
        assertTrue(WorkdayResolver.isWorkday(SATURDAY, exceptionMap(SATURDAY, 1)));
    }

    @Test
    @DisplayName("U-04 2026-03-05 周四标 day_type=2 → 休息（例外覆盖默认）")
    void shouldTreatThursdayAsRestWhenExceptionRest() {
        assertFalse(WorkdayResolver.isWorkday(THURSDAY, exceptionMap(THURSDAY, 2)));
    }

    @Test
    @DisplayName("U-05 例外值出现非 1/2 的脏数据 → 按休息处理且不抛异常（锁定「不崩」）")
    void shouldNotThrowOnUnexpectedDayType() {
        // 库里只允许 1/2；这里模拟历史脏数据（如 9）与「同日两行」被覆盖后的结果。
        // 判日不得因为脏数据抛异常 —— 一旦抛，整月日历与产能核算会一起挂掉。
        assertFalse(WorkdayResolver.isWorkday(THURSDAY, exceptionMap(THURSDAY, 9)));
        assertFalse(WorkdayResolver.isWorkday(THURSDAY, exceptionMap(THURSDAY, 0)));
    }

    @Test
    @DisplayName("U-06 2026-03 全月无例外 → 22 个工作日")
    void shouldCountMarchWorkdaysWithoutException() {
        assertEquals(22, WorkdayResolver.countWorkdays(
                LocalDate.of(2026, 3, 1), LocalDate.of(2026, 3, 31), null));
    }

    @Test
    @DisplayName("U-07 03-05 休息 + 03-07 上班 → 一减一增，仍是 22")
    void shouldKeepCountWhenOneRestAndOneWorkAdded() {
        Map<LocalDate, Integer> exceptions = exceptionMap(THURSDAY, 2, SATURDAY, 1);
        assertEquals(22, WorkdayResolver.countWorkdays(
                LocalDate.of(2026, 3, 1), LocalDate.of(2026, 3, 31), exceptions));
    }

    @Test
    @DisplayName("U-07b 只把 03-05 设休息 → 21；只把 03-07 设上班 → 23（单方向必须真的变数）")
    void shouldChangeCountWhenOnlyOneDirectionApplied() {
        assertEquals(21, WorkdayResolver.countWorkdays(
                LocalDate.of(2026, 3, 1), LocalDate.of(2026, 3, 31), exceptionMap(THURSDAY, 2)));
        assertEquals(23, WorkdayResolver.countWorkdays(
                LocalDate.of(2026, 3, 1), LocalDate.of(2026, 3, 31), exceptionMap(SATURDAY, 1)));
    }

    @Test
    @DisplayName("U-08 区间为单日 2026-03-07 且标上班 → 1")
    void shouldCountSingleDayRange() {
        assertEquals(1, WorkdayResolver.countWorkdays(SATURDAY, SATURDAY, exceptionMap(SATURDAY, 1)));
    }

    @Test
    @DisplayName("U-09 结束日期早于开始日期 → 2003")
    void shouldRejectReversedRange() {
        BizException e = assertThrows(BizException.class, () -> WorkdayResolver.countWorkdays(
                LocalDate.of(2026, 3, 31), LocalDate.of(2026, 3, 1), null));
        assertEquals(ErrorCode.RANGE_INVALID.getCode(), e.getCode());
    }

    @Test
    @DisplayName("U-09b 日期为 null → 1001，不抛 NPE")
    void shouldRejectNullDate() {
        BizException e = assertThrows(BizException.class,
                () -> WorkdayResolver.isWorkday(null, Collections.emptyMap()));
        assertEquals(ErrorCode.PARAM_INVALID.getCode(), e.getCode());
    }

    @Test
    @DisplayName("U-09c 2026-02 无例外 → 20 个工作日（跨月基准，防止只对 3 月写死）")
    void shouldCountFebruaryWorkdays() {
        assertEquals(20, WorkdayResolver.countWorkdays(
                LocalDate.of(2026, 2, 1), LocalDate.of(2026, 2, 28), null));
    }
}
