package com.team.capacity.line;

import com.team.capacity.common.exception.BizException;
import com.team.capacity.line.support.LinePeriod;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 统计周期解析：年度 / 季度 / 月度边界、默认期号、未来周期与非法值拒绝。
 */
@DisplayName("M-08 统计周期解析")
class LinePeriodTest {

    @Test
    @DisplayName("年度周期覆盖自然年 [1/1, 次年 1/1)")
    void shouldResolveYear() {
        LinePeriod period = LinePeriod.resolve(2026, null, 7);
        assertEquals("YEAR", period.getType().getCode());
        assertNull(period.getPeriodNo());
        assertEquals(LocalDateTime.of(2026, 1, 1, 0, 0), period.getStart());
        assertEquals(LocalDateTime.of(2027, 1, 1, 0, 0), period.getEnd());
        assertEquals("2026年度", period.getLabel());
        assertTrue(period.contains(LocalDateTime.of(2026, 12, 31, 23, 59, 59)));
        assertFalse(period.contains(LocalDateTime.of(2027, 1, 1, 0, 0)));
    }

    @Test
    @DisplayName("季度周期按自然季度切分，历史年缺省第 4 季度")
    void shouldResolveQuarter() {
        LinePeriod q4 = LinePeriod.resolve(2025, "quarter", null);
        assertEquals("QUARTER", q4.getType().getCode());
        assertEquals(4, q4.getPeriodNo());
        assertEquals(LocalDateTime.of(2025, 10, 1, 0, 0), q4.getStart());
        assertEquals(LocalDateTime.of(2026, 1, 1, 0, 0), q4.getEnd());
        assertEquals("2025年第4季度", q4.getLabel());

        LinePeriod q1 = LinePeriod.resolve(2025, "QUARTER", 1);
        assertEquals(LocalDateTime.of(2025, 1, 1, 0, 0), q1.getStart());
        assertEquals(LocalDateTime.of(2025, 4, 1, 0, 0), q1.getEnd());
    }

    @Test
    @DisplayName("月度周期覆盖自然月，历史年缺省 12 月")
    void shouldResolveMonth() {
        LinePeriod dec = LinePeriod.resolve(2025, "MONTH", null);
        assertEquals("MONTH", dec.getType().getCode());
        assertEquals(12, dec.getPeriodNo());
        assertEquals(LocalDateTime.of(2025, 12, 1, 0, 0), dec.getStart());
        assertEquals(LocalDateTime.of(2026, 1, 1, 0, 0), dec.getEnd());
        assertEquals("2025年12月", dec.getLabel());

        LinePeriod feb = LinePeriod.resolve(2025, "MONTH", 2);
        assertEquals(LocalDateTime.of(2025, 2, 1, 0, 0), feb.getStart());
        assertEquals(LocalDateTime.of(2025, 3, 1, 0, 0), feb.getEnd());
    }

    @Test
    @DisplayName("当前周期判定：包含当前时刻为当前，历史周期为只读")
    void shouldDetectCurrentPeriod() {
        LocalDateTime now = LocalDateTime.of(2026, 12, 23, 10, 0);
        assertTrue(LinePeriod.resolve(2026, "MONTH", 12).isCurrentAt(now));
        assertFalse(LinePeriod.resolve(2026, "MONTH", 11).isCurrentAt(now));
        assertTrue(LinePeriod.resolve(2026, "QUARTER", 4).isCurrentAt(now));
        assertFalse(LinePeriod.resolve(2026, "QUARTER", 3).isCurrentAt(now));
        assertTrue(LinePeriod.resolve(2026, "YEAR", null).isCurrentAt(now));
        assertFalse(LinePeriod.resolve(2025, "YEAR", null).isCurrentAt(now));
    }

    @Test
    @DisplayName("非法粒度、期号越界、未来周期均 1001")
    void shouldRejectInvalid() {
        int currentYear = LocalDate.now().getYear();
        assertEquals(1001, assertThrows(BizException.class,
                () -> LinePeriod.resolve(2026, "WEEK", null)).getCode());
        assertEquals(1001, assertThrows(BizException.class,
                () -> LinePeriod.resolve(2026, "MONTH", 0)).getCode());
        assertEquals(1001, assertThrows(BizException.class,
                () -> LinePeriod.resolve(2026, "MONTH", 13)).getCode());
        assertEquals(1001, assertThrows(BizException.class,
                () -> LinePeriod.resolve(2026, "QUARTER", 5)).getCode());
        if (LocalDate.now().getMonthValue() < 12) {
            int nextMonth = LocalDate.now().getMonthValue() + 1;
            BizException future = assertThrows(BizException.class,
                    () -> LinePeriod.resolve(currentYear, "MONTH", nextMonth));
            assertEquals("不能选择未来月份", future.getMessage());
        }
        BizException futureYear = assertThrows(BizException.class,
                () -> LinePeriod.resolve(currentYear + 1, "YEAR", null));
        assertEquals("不能选择未来年度", futureYear.getMessage());
    }
}
