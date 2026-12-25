package com.team.capacity.capacity;

import com.team.capacity.capacity.dto.CapacityRangeDTO;
import com.team.capacity.capacity.dto.TrendQueryDTO;
import com.team.capacity.capacity.service.impl.CapacityServiceImpl;
import com.team.capacity.capacity.vo.CapacitySummaryVO;
import com.team.capacity.capacity.vo.CapacityTaskVO;
import com.team.capacity.capacity.vo.PersonLoadItemVO;
import com.team.capacity.capacity.vo.PersonLoadVO;
import com.team.capacity.capacity.vo.TrendPointVO;
import com.team.capacity.capacity.vo.TrendVO;
import com.team.capacity.common.exception.BizException;
import com.team.capacity.common.exception.ErrorCode;
import com.team.capacity.config.domain.SettingSnapshot;
import com.team.capacity.config.service.ConfigQueryService;
import com.team.capacity.person.service.PersonQueryService;
import com.team.capacity.person.vo.CapacityPersonVO;
import com.team.capacity.task.service.TaskQueryService;
import com.team.capacity.task.vo.TaskMemberBriefVO;
import com.team.capacity.task.vo.TaskSliceVO;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 产能服务单测：只管<b>取数编排与视图组装</b>（公式已在 {@code CapacityCalculatorTest} 里锁死）。
 *
 * <p>这里要守住三件在纯函数测试里看不到的事：</p>
 * <ol>
 *   <li>区间非法时<b>一次查询都不发生</b> —— 校验必须前置，不能先查库再报错；</li>
 *   <li>计入状态集合<b>随配置开关变化</b>（C-13 / C-14），且已投产开关为 1 时不含 50；</li>
 *   <li>趋势的月份数、顺序、无空洞（C-22），且参数与人员名单<b>只取一次</b>。</li>
 * </ol>
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("M-03 产能服务编排")
class CapacityServiceImplTest {

    /** 基准区间开始 */
    private static final LocalDate MAR_01 = LocalDate.of(2026, 3, 1);

    /** 基准区间结束 */
    private static final LocalDate MAR_31 = LocalDate.of(2026, 3, 31);

    /** 基准系数 */
    private static final BigDecimal FACTOR = new BigDecimal("1.20");

    /** 基准工作日数 */
    private static final int WORKDAYS = 22;

    @Mock
    private ConfigQueryService configQueryService;

    @Mock
    private PersonQueryService personQueryService;

    @Mock
    private TaskQueryService taskQueryService;

    @InjectMocks
    private CapacityServiceImpl capacityService;

    // ------------------------------------------------------------------ 工具

    /**
     * 造区间入参。
     *
     * @param start 开始
     * @param end   结束
     * @return DTO
     */
    private static CapacityRangeDTO range(String start, String end) {
        CapacityRangeDTO dto = new CapacityRangeDTO();
        dto.setStartDate(start);
        dto.setEndDate(end);
        return dto;
    }

    /**
     * 造配置快照。
     *
     * @param onlineExcluded 已投产移出开关：1 移出 / 0 保留
     * @return 快照
     */
    private static SettingSnapshot setting(int onlineExcluded) {
        return new SettingSnapshot(FACTOR, onlineExcluded, 7, null, null);
    }

    /**
     * 造任务切片。
     */
    private static TaskSliceVO task(String id, String workload, LocalDate planStart, LocalDate planEnd,
                                     int status) {
        return task(id, workload, planStart, planEnd, planEnd, status);
    }

    /**
     * 造任务切片，显式指定投产日期（产能归属依据）。
     */
    private static TaskSliceVO task(String id, String workload, LocalDate planStart, LocalDate planEnd,
                                    LocalDate prodDate, int status) {
        return new TaskSliceVO(id, "RW-" + id, "任务" + id, new BigDecimal(workload),
                planStart, planEnd, prodDate, status, "开发中");
    }

    /**
     * 基准场景的三个任务（AC-1）。
     */
    private static List<TaskSliceVO> baseTasks() {
        return Arrays.asList(
                task("A", "40.0", MAR_01, MAR_31, 20),
                // B 跨到 4 月但 3 月投产，按新口径整笔 20.0 计入 3 月
                task("B", "20.0", LocalDate.of(2026, 3, 16), LocalDate.of(2026, 4, 15), MAR_31, 20),
                task("C", "100.0", MAR_01, MAR_31, 20));
    }

    /**
     * 造计产能人员。
     */
    private static CapacityPersonVO person(String id, String name) {
        return new CapacityPersonVO(id, name, 1, "自有");
    }

    /**
     * 算五人的基准名单。
     */
    private static List<CapacityPersonVO> fivePersons() {
        return Arrays.asList(person("P1", "张伟"), person("P2", "周杰"), person("P3", "李娜"),
                person("P4", "赵敏"), person("P5", "孙磊"));
    }

    /**
     * 基准场景的任务 → 参与人关系（AC-11）。
     */
    private static Map<String, List<TaskMemberBriefVO>> baseMembers() {
        Map<String, List<TaskMemberBriefVO>> map = new HashMap<>();
        map.put("A", Arrays.asList(new TaskMemberBriefVO("P1", 1), new TaskMemberBriefVO("P3", 0)));
        map.put("B", Arrays.asList(new TaskMemberBriefVO("P4", 1), new TaskMemberBriefVO("P5", 0)));
        map.put("C", Arrays.asList(new TaskMemberBriefVO("P1", 0), new TaskMemberBriefVO("P2", 1)));
        return map;
    }

    /**
     * 备好「基准区间」的三次取数返回值（不含任务列表，由用例自行给）。
     *
     * @param persons 计产能人员
     */
    private void stubBaseline(List<CapacityPersonVO> persons) {
        when(configQueryService.current()).thenReturn(setting(1));
        when(configQueryService.countWorkdays(MAR_01, MAR_31)).thenReturn(WORKDAYS);
        when(personQueryService.listCapacityPersons()).thenReturn(persons);
    }

    // ------------------------------------------------------------------ 区间校验

    @Test
    @DisplayName("C-20 区间倒置（S>E）：报 2003，且一次查询都不发生")
    void shouldRejectInvertedRangeBeforeQuerying() {
        BizException e = assertThrows(BizException.class,
                () -> capacityService.summary(range("2026-03-31", "2026-03-01")));

        assertEquals(ErrorCode.RANGE_INVALID.getCode(), e.getCode());
        // 校验必须前置：先查库再报错会让「非法请求」也压一次数据库
        verifyNoInteractions(configQueryService, personQueryService, taskQueryService);
    }

    @Test
    @DisplayName("C-20 区间跨度 367 天：报 2003")
    void shouldRejectRangeLongerThan366Days() {
        // 2026-01-01 ~ 2027-01-02 共 367 天
        BizException e = assertThrows(BizException.class,
                () -> capacityService.summary(range("2026-01-01", "2027-01-02")));

        assertEquals(ErrorCode.RANGE_INVALID.getCode(), e.getCode());
        verifyNoInteractions(configQueryService, personQueryService, taskQueryService);
    }

    @Test
    @DisplayName("区间恰好 366 天：放行（边界是「不超过」，不是「小于」）")
    void shouldAcceptExactly366Days() {
        LocalDate start = LocalDate.of(2026, 1, 1);
        LocalDate end = LocalDate.of(2027, 1, 1);
        when(configQueryService.current()).thenReturn(setting(1));
        when(configQueryService.countWorkdays(start, end)).thenReturn(260);
        when(personQueryService.listCapacityPersons()).thenReturn(Collections.emptyList());
        when(taskQueryService.listByProdDateRange(eq(start), eq(end), anyCollection()))
                .thenReturn(Collections.emptyList());

        CapacitySummaryVO vo = capacityService.summary(range("2026-01-01", "2027-01-01"));

        assertEquals(366, vo.getDayCount());
    }

    @Test
    @DisplayName("区间缺参 / 请求体缺失 / 格式错：一律 2003（前端按「区间问题」集中提示）")
    void shouldRejectMissingOrMalformedDate() {
        assertEquals(ErrorCode.RANGE_INVALID.getCode(),
                assertThrows(BizException.class, () -> capacityService.summary(null)).getCode());
        assertEquals(ErrorCode.RANGE_INVALID.getCode(),
                assertThrows(BizException.class, () -> capacityService.summary(range(null, "2026-03-31"))).getCode());
        // 不补零的写法不接受：宽松解析会让 2026-3-1 与 2026-03-01 在日志里看起来是两个区间
        assertEquals(ErrorCode.RANGE_INVALID.getCode(),
                assertThrows(BizException.class, () -> capacityService.summary(range("2026-3-1", "2026-03-31"))).getCode());
    }

    // ------------------------------------------------------------------ 计入状态集合

    @Test
    @DisplayName("C-13 默认（已投产移出=1）：计入集合为 10/20/30/40，不含 50")
    void shouldExcludeLiveTaskByDefault() {
        stubBaseline(fivePersons());
        when(taskQueryService.listByProdDateRange(eq(MAR_01), eq(MAR_31), anyCollection()))
                .thenReturn(baseTasks());

        CapacitySummaryVO vo = capacityService.summary(range("2026-03-01", "2026-03-31"));

        assertEquals(Arrays.asList(10, 20, 30, 40), vo.getIncludedStatus());
        assertEquals(1, vo.getOnlineExcluded());
    }

    @Test
    @DisplayName("C-14 已投产移出=0 时 50 计入，60/70/80 仍不计")
    void shouldIncludeLiveTaskWhenSwitchOff() {
        when(configQueryService.current()).thenReturn(setting(0));
        when(configQueryService.countWorkdays(MAR_01, MAR_31)).thenReturn(WORKDAYS);
        when(personQueryService.listCapacityPersons()).thenReturn(fivePersons());
        when(taskQueryService.listByProdDateRange(eq(MAR_01), eq(MAR_31), anyCollection()))
                .thenReturn(baseTasks());

        CapacitySummaryVO vo = capacityService.summary(range("2026-03-01", "2026-03-31"));

        assertEquals(Arrays.asList(10, 20, 30, 40, 50), vo.getIncludedStatus());
        assertEquals(0, vo.getOnlineExcluded());
    }

    @Test
    @DisplayName("计入集合必须真的传给任务查询，而不是只回显给前端")
    void shouldPassIncludedStatusToTaskQuery() {
        stubBaseline(fivePersons());
        when(taskQueryService.listByProdDateRange(eq(MAR_01), eq(MAR_31), anyCollection()))
                .thenReturn(baseTasks());

        capacityService.summary(range("2026-03-01", "2026-03-31"));

        ArgumentCaptor<Collection<Integer>> captor = ArgumentCaptor.forClass(Collection.class);
        verify(taskQueryService).listByProdDateRange(eq(MAR_01), eq(MAR_31), captor.capture());
        assertEquals(Arrays.asList(10, 20, 30, 40), new ArrayList<>(captor.getValue()));
    }

    // ------------------------------------------------------------------ summary 视图

    @Test
    @DisplayName("AC-1 summary 视图：五个数值 + 明细 + 口径字段原样回传")
    void shouldAssembleSummaryView() {
        stubBaseline(fivePersons());
        when(taskQueryService.listByProdDateRange(eq(MAR_01), eq(MAR_31), anyCollection()))
                .thenReturn(baseTasks());

        CapacitySummaryVO vo = capacityService.summary(range("2026-03-01", "2026-03-31"));

        assertEquals("2026-03-01", vo.getStartDate());
        assertEquals("2026-03-31", vo.getEndDate());
        assertEquals(31, vo.getDayCount());
        assertEquals(WORKDAYS, vo.getWorkdayCount());
        assertEquals(5, vo.getCapacityPersonCount());
        assertEquals(0, FACTOR.compareTo(vo.getSaturationFactor()));
        assertEquals(3, vo.getTaskCount(), "taskCount 必须等于明细长度");
        assertEquals(3, vo.getBreakdown().size());
        assertEquals(0, new BigDecimal("160.0").compareTo(vo.getWorkload()));
        assertEquals(0, new BigDecimal("132.0").compareTo(vo.getCapacity()));
        assertEquals(0, new BigDecimal("28.0").compareTo(vo.getGap()));
        assertEquals(0, new BigDecimal("21.2").compareTo(vo.getGapRatio()));
        assertEquals(3, vo.getAlertLevel());
        // 文案由后端给，前端不做码值映射（改文案只改一处）
        assertEquals("预警", vo.getAlertLevelDesc());
    }

    @Test
    @DisplayName("明细行带 fmt 后的日期与状态文案，让人能对上号")
    void shouldFormatBreakdownRow() {
        stubBaseline(fivePersons());
        when(taskQueryService.listByProdDateRange(eq(MAR_01), eq(MAR_31), anyCollection()))
                .thenReturn(baseTasks());

        CapacitySummaryVO vo = capacityService.summary(range("2026-03-01", "2026-03-31"));
        CapacityTaskVO row = vo.getBreakdown().get(1);

        assertEquals("B", row.getTaskId());
        assertEquals("2026-03-16", row.getPlanStartDate());
        assertEquals("2026-04-15", row.getPlanEndDate());
        assertEquals("开发中", row.getStatusDesc());
        assertEquals(31, row.getPlanDays());
        assertEquals("2026-03-31", row.getProdDate());
        assertEquals(0, new BigDecimal("20.0").compareTo(row.getAllocated()));
    }

    // ------------------------------------------------------------------ personLoad

    @Test
    @DisplayName("AC-11 personLoad 视图：70.0 / 265.2 / 预警，且后端已按占比降序排好")
    void shouldAssemblePersonLoadAndSort() {
        // 人员刻意打乱顺序：验证排序在后端完成，前端不重排
        List<CapacityPersonVO> persons = Arrays.asList(person("P5", "孙磊"), person("P4", "赵敏"),
                person("P3", "李娜"), person("P2", "周杰"), person("P1", "张伟"));
        stubBaseline(persons);
        when(taskQueryService.listByProdDateRange(eq(MAR_01), eq(MAR_31), anyCollection()))
                .thenReturn(baseTasks());
        when(taskQueryService.mapMembersByTaskIds(anyCollection())).thenReturn(baseMembers());

        PersonLoadVO vo = capacityService.personLoad(range("2026-03-01", "2026-03-31"));

        assertEquals(5, vo.getPersonCount());
        assertEquals(5, vo.getItems().size());
        assertEquals(WORKDAYS, vo.getWorkdayCount());
        assertEquals(0, FACTOR.compareTo(vo.getSaturationFactor()));
        List<String> order = new ArrayList<>();
        for (PersonLoadItemVO item : vo.getItems()) {
            order.add(item.getPersonName());
        }
        // 赵敏、孙磊同为 10.0 人天（占比 37.9% 并列），按姓名升序：孙磊在前
        assertEquals(Arrays.asList("张伟", "周杰", "李娜", "孙磊", "赵敏"), order);

        PersonLoadItemVO first = vo.getItems().get(0);
        assertEquals(0, new BigDecimal("70.0").compareTo(first.getWorkload()));
        assertEquals(0, new BigDecimal("265.2").compareTo(first.getLoadRatio()));
        assertEquals(3, first.getAlertLevel());
        assertEquals("预警", first.getAlertLevelDesc());
        assertEquals("自有", first.getPersonTypeDesc());
    }

    @Test
    @DisplayName("C-18 / C-19 无任务人员也在 items 里，idleCount 只数 workload=0 的人")
    void shouldCountIdleAndOverloaded() {
        List<CapacityPersonVO> persons = new ArrayList<>(fivePersons());
        persons.add(person("P6", "王五"));
        when(configQueryService.current()).thenReturn(setting(1));
        when(configQueryService.countWorkdays(MAR_01, MAR_31)).thenReturn(WORKDAYS);
        when(personQueryService.listCapacityPersons()).thenReturn(persons);
        when(taskQueryService.listByProdDateRange(eq(MAR_01), eq(MAR_31), anyCollection()))
                .thenReturn(baseTasks());
        when(taskQueryService.mapMembersByTaskIds(anyCollection())).thenReturn(baseMembers());

        PersonLoadVO vo = capacityService.personLoad(range("2026-03-01", "2026-03-31"));

        assertEquals(6, vo.getPersonCount());
        assertEquals(2, vo.getOverloadedCount(), "张伟 70.0 与周杰 50.0 超载（产能 26.4）");
        assertEquals(1, vo.getIdleCount(), "只有王五一点活没排");

        PersonLoadItemVO idle = vo.getItems().get(vo.getItems().size() - 1);
        assertEquals("王五", idle.getPersonName());
        assertEquals(0, idle.getWorkload().signum());
        assertEquals(0, idle.getLoadRatio().signum(), "占比 0 就是「一点活没排」，不用负数也不用另设标记");
        assertEquals(1, idle.getAlertLevel());
    }

    @Test
    @DisplayName("personLoad 只为有归属的任务取参与人（不重叠的任务不去查关系表）")
    void shouldOnlyFetchMembersOfAllocatedTasks() {
        // 加一个完全在区间外的任务：它不该出现在明细，也不该被送去查参与人
        List<TaskSliceVO> tasks = new ArrayList<>(baseTasks());
        tasks.add(task("X", "40.0", LocalDate.of(2026, 5, 1), LocalDate.of(2026, 5, 31), 20));
        stubBaseline(fivePersons());
        when(taskQueryService.listByProdDateRange(eq(MAR_01), eq(MAR_31), anyCollection())).thenReturn(tasks);
        when(taskQueryService.mapMembersByTaskIds(anyCollection())).thenReturn(baseMembers());

        capacityService.personLoad(range("2026-03-01", "2026-03-31"));

        ArgumentCaptor<Collection<String>> captor = ArgumentCaptor.forClass(Collection.class);
        verify(taskQueryService).mapMembersByTaskIds(captor.capture());
        assertEquals(Arrays.asList("A", "B", "C"), new ArrayList<>(captor.getValue()));
    }

    // ------------------------------------------------------------------ trend

    @Test
    @DisplayName("C-21 months=13 / months=0：一律 1001，且不查库")
    void shouldRejectMonthsOutOfRange() {
        BizException tooMany = assertThrows(BizException.class, () -> capacityService.trend(trend(13, "2026-03")));
        assertEquals(ErrorCode.PARAM_INVALID.getCode(), tooMany.getCode());

        BizException tooFew = assertThrows(BizException.class, () -> capacityService.trend(trend(0, "2026-03")));
        assertEquals(ErrorCode.PARAM_INVALID.getCode(), tooFew.getCode());

        verifyNoInteractions(configQueryService, personQueryService, taskQueryService);
    }

    @Test
    @DisplayName("months 缺失 / endMonth 格式错：报 1001")
    void shouldRejectMissingMonthsOrMalformedMonth() {
        assertEquals(ErrorCode.PARAM_INVALID.getCode(),
                assertThrows(BizException.class, () -> capacityService.trend(null)).getCode());
        assertEquals(ErrorCode.PARAM_INVALID.getCode(),
                assertThrows(BizException.class, () -> capacityService.trend(trend(null, "2026-03"))).getCode());
        assertEquals(ErrorCode.PARAM_INVALID.getCode(),
                assertThrows(BizException.class, () -> capacityService.trend(trend(6, "2026-3"))).getCode());
    }

    @Test
    @DisplayName("C-22 趋势 6 个月：升序、无空洞，无数据月份也给一条 0 值记录")
    void shouldReturnSixAscendingPoints() {
        when(configQueryService.current()).thenReturn(setting(1));
        when(personQueryService.listCapacityPersons()).thenReturn(fivePersons());
        when(configQueryService.countWorkdays(any(), any())).thenReturn(WORKDAYS);
        when(taskQueryService.listByProdDateRange(any(), any(), anyCollection())).thenReturn(Collections.emptyList());

        TrendVO vo = capacityService.trend(trend(6, "2026-03"));

        assertEquals(6, vo.getMonths());
        assertEquals(6, vo.getItems().size());
        List<String> months = new ArrayList<>();
        for (TrendPointVO point : vo.getItems()) {
            months.add(point.getMonth());
        }
        assertEquals(Arrays.asList("2025-10", "2025-11", "2025-12", "2026-01", "2026-02", "2026-03"), months);

        TrendPointVO first = vo.getItems().get(0);
        // 「那个月真的一天没排」是有意义的结论，所以给 0 而不是缺一条（折线会断）
        assertEquals(0, first.getWorkload().signum());
        assertEquals(1, first.getWorkload().scale());
        assertEquals(0, new BigDecimal("132.0").compareTo(first.getCapacity()));
        assertEquals(1, first.getAlertLevel());
        assertEquals("正常", first.getAlertLevelDesc());
    }

    @Test
    @DisplayName("趋势里参数与人员名单只取一次（12 个月不该查 12 遍同一份名单）")
    void shouldFetchSettingAndPersonsOnceForTrend() {
        when(configQueryService.current()).thenReturn(setting(1));
        when(personQueryService.listCapacityPersons()).thenReturn(fivePersons());
        when(configQueryService.countWorkdays(any(), any())).thenReturn(WORKDAYS);
        when(taskQueryService.listByProdDateRange(any(), any(), anyCollection())).thenReturn(Collections.emptyList());

        capacityService.trend(trend(12, "2026-03"));

        verify(configQueryService, times(1)).current();
        verify(personQueryService, times(1)).listCapacityPersons();
        // 工作日与任务切片是逐月的事，必须查 12 次
        verify(configQueryService, times(12)).countWorkdays(any(), any());
        verify(taskQueryService, times(12)).listByProdDateRange(any(), any(), anyCollection());
    }

    @Test
    @DisplayName("趋势缺省结束月：取业务时区当前月，不抛异常")
    void shouldDefaultEndMonthToCurrentMonth() {
        when(configQueryService.current()).thenReturn(setting(1));
        when(personQueryService.listCapacityPersons()).thenReturn(fivePersons());
        when(configQueryService.countWorkdays(any(), any())).thenReturn(WORKDAYS);
        when(taskQueryService.listByProdDateRange(any(), any(), anyCollection())).thenReturn(Collections.emptyList());

        TrendVO vo = capacityService.trend(trend(3, null));

        assertEquals(3, vo.getItems().size());
        String expectedEnd = java.time.format.DateTimeFormatter.ofPattern("yyyy-MM")
                .format(YearMonth.now(java.time.ZoneId.of("Asia/Shanghai")));
        assertEquals(expectedEnd, vo.getItems().get(vo.getItems().size() - 1).getMonth());
    }

    @Test
    @DisplayName("P=0 且区间无活：summary 全程不炸，缺口率为 null（前端显「—」）")
    void shouldTolerateNoPersonAndNoTask() {
        when(configQueryService.current()).thenReturn(setting(1));
        when(configQueryService.countWorkdays(MAR_01, MAR_31)).thenReturn(WORKDAYS);
        when(personQueryService.listCapacityPersons()).thenReturn(Collections.emptyList());
        when(taskQueryService.listByProdDateRange(eq(MAR_01), eq(MAR_31), anyCollection()))
                .thenReturn(Collections.emptyList());

        CapacitySummaryVO vo = capacityService.summary(range("2026-03-01", "2026-03-31"));

        assertEquals(0, vo.getCapacityPersonCount());
        assertEquals(0, vo.getTaskCount());
        assertNull(vo.getGapRatio());
        assertEquals(0, vo.getCapacity().signum());
        assertEquals(1, vo.getAlertLevel());
    }

    /**
     * 造趋势入参。
     *
     * @param months   月份数，可为 null
     * @param endMonth 结束月份，可为 null
     * @return DTO
     */
    private static TrendQueryDTO trend(Integer months, String endMonth) {
        TrendQueryDTO dto = new TrendQueryDTO();
        dto.setMonths(months);
        dto.setEndMonth(endMonth);
        return dto;
    }
}
