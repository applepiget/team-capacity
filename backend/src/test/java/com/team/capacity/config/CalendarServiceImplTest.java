package com.team.capacity.config;

import com.team.capacity.common.exception.BizException;
import com.team.capacity.common.exception.ErrorCode;
import com.team.capacity.config.dto.CalendarDaySaveDTO;
import com.team.capacity.config.dto.CalendarSaveDTO;
import com.team.capacity.config.entity.CalendarDayEntity;
import com.team.capacity.config.mapper.CalendarDayMapper;
import com.team.capacity.config.service.impl.CalendarServiceImpl;
import com.team.capacity.config.vo.CalendarDayVO;
import com.team.capacity.config.vo.CalendarMonthVO;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 日历服务单测：对应方案 U-14~U-18 与 AC-4 / AC-5 / AC-6 / AC-7 / AC-8 / AC-9。
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("M-04 工作日历")
class CalendarServiceImplTest extends ConfigTestSupport {

    @Mock
    private CalendarDayMapper calendarDayMapper;

    @InjectMocks
    private CalendarServiceImpl calendarService;

    private static CalendarDayEntity exceptionRow(String date, int dayType, String remark) {
        CalendarDayEntity entity = new CalendarDayEntity();
        entity.setId("191000000000000000" + dayType);
        entity.setCalendarDate(LocalDate.parse(date));
        entity.setDayType(dayType);
        entity.setRemark(remark);
        entity.setCreatedAt(LocalDateTime.of(2026, 12, 7, 10, 0));
        entity.setUpdatedAt(LocalDateTime.of(2026, 12, 7, 10, 0));
        entity.setCreatedBy("system");
        entity.setUpdatedBy("system");
        return entity;
    }

    private static CalendarDaySaveDTO change(String date, Integer dayType, String remark) {
        CalendarDaySaveDTO dto = new CalendarDaySaveDTO();
        dto.setCalendarDate(date);
        dto.setDayType(dayType);
        dto.setRemark(remark);
        return dto;
    }

    private static CalendarSaveDTO saveDTO(Integer year, Integer month, CalendarDaySaveDTO... days) {
        CalendarSaveDTO dto = new CalendarSaveDTO();
        dto.setYear(year);
        dto.setMonth(month);
        dto.setDays(new ArrayList<>(Arrays.asList(days)));
        return dto;
    }

    @Test
    @DisplayName("U-18 / AC-4 calendarList(2026,3) → 31 行、工作日 22、休息 9")
    void shouldReturnWholeMonthView() {
        when(calendarDayMapper.selectList(any())).thenReturn(Collections.emptyList());

        CalendarMonthVO view = calendarService.monthView(2026, 3);

        assertEquals(2026, view.getYear());
        assertEquals(3, view.getMonth());
        assertEquals(31, view.getDays().size());
        assertEquals(22, view.getWorkdayCount());
        assertEquals(9, view.getRestDayCount());
        assertEquals(31, view.getWorkdayCount() + view.getRestDayCount());

        CalendarDayVO firstDay = view.getDays().get(0);
        assertEquals("2026-03-01", firstDay.getCalendarDate());
        assertEquals(7, firstDay.getDayOfWeek(), "2026-03-01 是周日");
        assertFalse(firstDay.getIsWorkday());
        assertFalse(firstDay.getDefaultWorkday(), "周日默认就是休息");
        assertFalse(firstDay.getIsException());
        assertEquals(2, firstDay.getDayType());
        assertNull(firstDay.getRemark());
    }

    @Test
    @DisplayName("AC-5 03-05 设休息 → 工作日 21，该日 isWorkday=false 且 isException=true")
    void shouldReflectRestException() {
        when(calendarDayMapper.selectList(any()))
                .thenReturn(Collections.singletonList(exceptionRow("2026-03-05", 2, "团建")));

        CalendarMonthVO view = calendarService.monthView(2026, 3);

        assertEquals(21, view.getWorkdayCount());
        CalendarDayVO day = view.getDays().get(4);
        assertEquals("2026-03-05", day.getCalendarDate());
        assertFalse(day.getIsWorkday());
        assertTrue(day.getDefaultWorkday(), "周四默认是工作日 —— 该字段是「回到默认」时前端上色的唯一依据");
        assertTrue(day.getIsException());
        assertEquals(2, day.getDayType());
        assertEquals("团建", day.getRemark());
    }

    @Test
    @DisplayName("AC-6（孤立场景）只把 03-07 周六设上班 → 工作日 23，该日 isWorkday=true 且 isException=true")
    void shouldReflectWorkException() {
        when(calendarDayMapper.selectList(any()))
                .thenReturn(Collections.singletonList(exceptionRow("2026-03-07", 1, null)));

        CalendarMonthVO view = calendarService.monthView(2026, 3);

        // 注意：方案 AC-6 写的「22 = 21 + 1」是接续 AC-5（03-05 已设休息）的累积场景。
        // 孤立执行（库里只有 03-07 这一条例外）时基准是 22，加一天必得 23；
        // 若这里断言 22，就等于把「AC 必须按顺序累积执行」这个隐含前提当成了数值本身。
        // 累积场景见 shouldKeepCountWithBothDirections。
        assertEquals(23, view.getWorkdayCount());
        CalendarDayVO day = view.getDays().get(6);
        assertEquals("2026-03-07", day.getCalendarDate());
        assertTrue(day.getIsWorkday());
        assertFalse(day.getDefaultWorkday(), "周六默认休息，当天是因例外才上班");
        assertTrue(day.getIsException());
        assertEquals(1, day.getDayType());
        assertNull(day.getRemark());
    }

    @Test
    @DisplayName("AC-5+AC-6 一减一增 → 工作日仍 22（与 UI 稿示例一致）")
    void shouldKeepCountWithBothDirections() {
        when(calendarDayMapper.selectList(any()))
                .thenReturn(Arrays.asList(exceptionRow("2026-03-05", 2, "休息"), exceptionRow("2026-03-07", 1, "上班")));

        CalendarMonthVO view = calendarService.monthView(2026, 3);

        assertEquals(22, view.getWorkdayCount());
        assertEquals(9, view.getRestDayCount());
    }

    @Test
    @DisplayName("AC-8 / U-14 同一批提交两条相同日期 → 2005，整批不写")
    void shouldRejectDuplicateDateInBatch() {
        BizException e = assertThrows(BizException.class, () -> calendarService.save(saveDTO(2026, 3,
                change("2026-03-05", 2, null), change("2026-03-05", 1, null))));

        assertEquals(ErrorCode.CALENDAR_INVALID.getCode(), e.getCode());
        verify(calendarDayMapper, never()).insert(any());
        verify(calendarDayMapper, never()).updateById(any());
        verify(calendarDayMapper, never()).deleteById(any());
    }

    @Test
    @DisplayName("AC-9 / U-15 2026-02-30 → 2005「日期不存在」，不写库")
    void shouldRejectNonExistentDate() {
        BizException e = assertThrows(BizException.class, () -> calendarService.save(saveDTO(2026, 2,
                change("2026-02-30", 2, null))));

        assertEquals(ErrorCode.CALENDAR_INVALID.getCode(), e.getCode());
        assertTrue(e.getMessage().contains("日期不存在"), "提示需指明日期不存在，而不是泛泛的参数不合法");
        verify(calendarDayMapper, never()).insert(any());
    }

    @Test
    @DisplayName("U-15b 2026-03-32 / 2026-3-5 格式变体 → 2005")
    void shouldRejectOverflowDayAndLooseFormat() {
        assertEquals(ErrorCode.CALENDAR_INVALID.getCode(), assertThrows(BizException.class,
                () -> calendarService.save(saveDTO(2026, 3, change("2026-03-32", 2, null)))).getCode());
        assertEquals(ErrorCode.CALENDAR_INVALID.getCode(), assertThrows(BizException.class,
                () -> calendarService.save(saveDTO(2026, 3, change("2026-3-5", 2, null)))).getCode());
    }

    @Test
    @DisplayName("U-16 传 2026-04-01 但 month=3 → 2005")
    void shouldRejectDateOutsideRequestedMonth() {
        BizException e = assertThrows(BizException.class, () -> calendarService.save(saveDTO(2026, 3,
                change("2026-04-01", 1, null))));

        assertEquals(ErrorCode.CALENDAR_INVALID.getCode(), e.getCode());
        assertTrue(e.getMessage().contains("不属于"));
        verify(calendarDayMapper, never()).insert(any());
    }

    @Test
    @DisplayName("U-17 同一批保存两次 → 第一次 insert、第二次 update，行数不增（幂等）")
    void shouldBeIdempotentOnRepeatedSave() {
        CalendarDaySaveDTO day = change("2026-03-05", 2, "团建");
        when(calendarDayMapper.selectOne(any())).thenReturn(null, exceptionRow("2026-03-05", 2, "团建"));
        when(calendarDayMapper.selectList(any())).thenReturn(Collections.emptyList());

        calendarService.save(saveDTO(2026, 3, day));
        calendarService.save(saveDTO(2026, 3, day));

        verify(calendarDayMapper, times(1)).insert(any());
        verify(calendarDayMapper, times(1)).updateById(any());
    }

    @Test
    @DisplayName("dayType=0 → 删除该例外（回到默认），不插不更")
    void shouldDeleteExceptionWhenDayTypeZero() {
        when(calendarDayMapper.selectOne(any())).thenReturn(exceptionRow("2026-03-05", 2, "团建"));
        when(calendarDayMapper.selectList(any())).thenReturn(Collections.emptyList());

        calendarService.save(saveDTO(2026, 3, change("2026-03-05", 0, null)));

        ArgumentCaptor<CalendarDayEntity> deleted = ArgumentCaptor.forClass(CalendarDayEntity.class);
        verify(calendarDayMapper, never()).insert(any());
        verify(calendarDayMapper, never()).updateById(any());
        verify(calendarDayMapper).deleteById(deleted.capture());
        assertEquals("1910000000000000002", deleted.getValue());
    }

    @Test
    @DisplayName("dayType=0 且库里本无例外 → 静默跳过（幂等删除）")
    void shouldSkipDeleteWhenExceptionAbsent() {
        when(calendarDayMapper.selectOne(any())).thenReturn(null);
        when(calendarDayMapper.selectList(any())).thenReturn(Collections.emptyList());

        calendarService.save(saveDTO(2026, 3, change("2026-03-05", 0, null)));

        verify(calendarDayMapper, never()).deleteById(any());
        verify(calendarDayMapper, never()).insert(any());
    }

    @Test
    @DisplayName("dayType=3 → 1001；年份 1999、月份 13 → 1001；空 days → 1001")
    void shouldRejectIllegalArguments() {
        assertEquals(ErrorCode.PARAM_INVALID.getCode(), assertThrows(BizException.class,
                () -> calendarService.save(saveDTO(2026, 3, change("2026-03-05", 3, null)))).getCode());
        assertEquals(ErrorCode.PARAM_INVALID.getCode(), assertThrows(BizException.class,
                () -> calendarService.save(saveDTO(1999, 3, change("1999-03-05", 1, null)))).getCode());
        assertEquals(ErrorCode.PARAM_INVALID.getCode(), assertThrows(BizException.class,
                () -> calendarService.save(saveDTO(2026, 13, change("2026-03-05", 1, null)))).getCode());
        assertEquals(ErrorCode.PARAM_INVALID.getCode(), assertThrows(BizException.class,
                () -> calendarService.save(saveDTO(2026, 3))).getCode());
        verify(calendarDayMapper, never()).insert(any());
    }

    @Test
    @DisplayName("备注超 100 字 → 1001；备注空白 → 归一为 null 落库")
    void shouldNormalizeRemark() {
        assertEquals(ErrorCode.PARAM_INVALID.getCode(), assertThrows(BizException.class,
                () -> calendarService.save(saveDTO(2026, 3,
                        change("2026-03-05", 2, repeat('字', 101))))).getCode());

        when(calendarDayMapper.selectOne(any())).thenReturn(null);
        when(calendarDayMapper.selectList(any())).thenReturn(Collections.emptyList());

        calendarService.save(saveDTO(2026, 3, change("2026-03-05", 2, "   ")));

        ArgumentCaptor<CalendarDayEntity> captor = ArgumentCaptor.forClass(CalendarDayEntity.class);
        verify(calendarDayMapper).insert(captor.capture());
        assertNull(captor.getValue().getRemark(), "空白备注应存 null，而不是空串");
        assertEquals(2, captor.getValue().getDayType());
        assertEquals("system", captor.getValue().getCreatedBy());
    }

    @Test
    @DisplayName("单批超过 62 天 → 1001")
    void shouldRejectTooManyDays() {
        List<CalendarDaySaveDTO> days = new ArrayList<>();
        for (int i = 0; i < 63; i++) {
            days.add(change("2026-03-0" + (i % 9 + 1), 1, null));
        }
        CalendarSaveDTO dto = new CalendarSaveDTO();
        dto.setYear(2026);
        dto.setMonth(3);
        dto.setDays(days);

        assertEquals(ErrorCode.PARAM_INVALID.getCode(),
                assertThrows(BizException.class, () -> calendarService.save(dto)).getCode());
        verify(calendarDayMapper, never()).insert(any());
    }

    private static String repeat(char ch, int times) {
        StringBuilder builder = new StringBuilder(times);
        for (int i = 0; i < times; i++) {
            builder.append(ch);
        }
        return builder.toString();
    }
}
