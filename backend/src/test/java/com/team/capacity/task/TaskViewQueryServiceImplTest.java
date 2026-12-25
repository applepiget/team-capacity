package com.team.capacity.task;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.team.capacity.common.exception.BizException;
import com.team.capacity.common.exception.ErrorCode;
import com.team.capacity.config.domain.SettingSnapshot;
import com.team.capacity.config.service.ConfigQueryService;
import com.team.capacity.person.service.PersonQueryService;
import com.team.capacity.task.entity.TaskEntity;
import com.team.capacity.task.mapper.TaskMapper;
import com.team.capacity.task.mapper.TaskMemberMapper;
import com.team.capacity.task.service.impl.TaskQueryServiceImpl;
import com.team.capacity.task.vo.DeliveryBucketVO;
import com.team.capacity.task.vo.DeliveryStatsVO;
import com.team.capacity.task.vo.MilestoneItemVO;
import com.team.capacity.task.vo.MilestoneUpcomingVO;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * P1 两视图单测：里程碑临近（API-12）与版本交付统计（API-22）。
 *
 * <p>三条取数路径（ft / release / prod 三列各查一次）在 Mockito 里体现为
 * <b>三次连续调用</b>，因此断言查询次数本身也是契约的一部分：
 * 若有人把三列合并成一次 SQL {@code OR} 查询，这里的 {@code times(3)} 会先红。</p>
 */
@SuppressWarnings({"unchecked", "rawtypes"})
@ExtendWith(MockitoExtension.class)
@DisplayName("M-02 P1 两视图")
class TaskViewQueryServiceImplTest extends TaskTestSupport {

    /** 与实现同源的业务时区：测试里的「今天」必须和被测代码算的是同一天 */
    private static final ZoneId BIZ_ZONE = ZoneId.of("Asia/Shanghai");

    @Mock
    private TaskMapper taskMapper;

    @Mock
    private TaskMemberMapper taskMemberMapper;

    @Mock
    private PersonQueryService personQueryService;

    @Mock
    private ConfigQueryService configQueryService;

    @InjectMocks
    private TaskQueryServiceImpl taskQueryService;

    // ---------------------------------------------------------------- 里程碑临近

    @Test
    @DisplayName("TC-TM-060 days 缺省取 M-04 配置并回显（配置 14 → 回显 14）")
    void shouldUseConfiguredNearDays() {
        when(configQueryService.current()).thenReturn(snapshot(14));
        when(taskMapper.selectList(any())).thenReturn(new ArrayList<>());

        MilestoneUpcomingVO vo = taskQueryService.upcomingMilestones(null);

        assertEquals(14, vo.getDays());
        assertTrue(vo.getList().isEmpty());
    }

    @Test
    @DisplayName("TC-TM-060b 配置被直接改库成 99（越界）时按上限 30 处理，不放大窗口")
    void shouldClampOversizedConfiguredNearDays() {
        when(configQueryService.current()).thenReturn(snapshot(99));
        when(taskMapper.selectList(any())).thenReturn(new ArrayList<>());

        assertEquals(30, taskQueryService.upcomingMilestones(null).getDays());
    }

    @Test
    @DisplayName("TC-TM-062 days 越界（31 / -1）报 1001，且不查库")
    void shouldRejectOutOfRangeDays() {
        assertEquals(ErrorCode.PARAM_INVALID.getCode(),
                assertThrows(BizException.class, () -> taskQueryService.upcomingMilestones(31)).getCode());
        assertEquals(ErrorCode.PARAM_INVALID.getCode(),
                assertThrows(BizException.class, () -> taskQueryService.upcomingMilestones(-1)).getCode());
        verify(taskMapper, never()).selectList(any());
    }

    @Test
    @DisplayName("TC-TM-061 一任务 ft 与 release 均在窗口内 → 只出一条，取更早的 ft")
    void shouldEmitOnlyNearestMilestone() {
        LocalDate today = LocalDate.now(BIZ_ZONE);
        // ft 在 1 天后、release 在 5 天后，窗口 7 天：两条都能命中，但只应出 ft
        TaskEntity task = task("T1", "RW-20261208-001", "对账中心重构", "4.0")
                .ft(today.plusDays(1)).release(today.plusDays(5)).prod(today.plusDays(20)).build();
        when(taskMapper.selectList(any())).thenReturn(Collections.singletonList(task));

        MilestoneUpcomingVO vo = taskQueryService.upcomingMilestones(7);

        assertEquals(1, vo.getList().size(), "一任务一条");
        MilestoneItemVO item = vo.getList().get(0);
        assertEquals(1, item.getMilestoneType(), "取最近节点 = 功能测试版");
        assertEquals("功能测试版", item.getMilestoneTypeDesc());
        assertEquals(1, item.getDaysLeft());
        assertEquals("RW-20261208-001", item.getTaskNo());
        assertEquals("开发中", item.getStatusDesc());
    }

    @Test
    @DisplayName("TC-TM-061b 两个节点同一天 → 按 ft → release → prod 优先级取前者")
    void shouldPreferEarlierTypeOnSameDate() {
        LocalDate today = LocalDate.now(BIZ_ZONE);
        LocalDate sameDay = today.plusDays(2);
        TaskEntity task = task("T1", "RW-20261208-002", "同天双节点", "2.0")
                .ft(sameDay).release(sameDay).prod(today.plusDays(9)).build();
        when(taskMapper.selectList(any())).thenReturn(Collections.singletonList(task));

        assertEquals(1, taskQueryService.upcomingMilestones(7).getList().get(0).getMilestoneType());
    }

    @Test
    @DisplayName("TC-TM-061c 只有正式版在窗口内 → 出正式版，daysLeft 与日期一致")
    void shouldEmitReleaseWhenOnlyReleaseInWindow() {
        LocalDate today = LocalDate.now(BIZ_ZONE);
        TaskEntity task = task("T1", "RW-20261208-003", "只命中正式版", "3.0")
                .ft(today.minusDays(30)).release(today.plusDays(3)).prod(today.plusDays(40)).build();
        when(taskMapper.selectList(any())).thenReturn(Collections.singletonList(task));

        MilestoneItemVO item = taskQueryService.upcomingMilestones(7).getList().get(0);
        assertEquals(2, item.getMilestoneType());
        assertEquals(3, item.getDaysLeft());
        assertEquals(today.plusDays(3), item.getMilestoneDate());
    }

    @Test
    @DisplayName("TC-TM-061d 节点在今天之前（已过期）不算临近，列表为空")
    void shouldIgnorePastMilestone() {
        LocalDate today = LocalDate.now(BIZ_ZONE);
        TaskEntity task = task("T1", "RW-20261208-004", "过期节点", "3.0")
                .ft(today.minusDays(1)).release(today.minusDays(2)).prod(today.minusDays(3)).build();
        when(taskMapper.selectList(any())).thenReturn(Collections.singletonList(task));

        assertTrue(taskQueryService.upcomingMilestones(7).getList().isEmpty());
    }

    @Test
    @DisplayName("TC-TM-063 终态码（60 已关闭 / 80 已取消）下推到 SQL 的 NOT IN，不由应用层过滤")
    void shouldExcludeTerminalStatusInQuery() {
        when(taskMapper.selectList(any())).thenReturn(new ArrayList<>());

        taskQueryService.upcomingMilestones(7);

        ArgumentCaptor<LambdaQueryWrapper> captor = ArgumentCaptor.forClass(LambdaQueryWrapper.class);
        verify(taskMapper, times(3)).selectList(captor.capture());
        LambdaQueryWrapper wrapper = captor.getAllValues().get(0);
        // 参数是懒渲染的：先求一次 SQL 片段，参数表才会被填充（否则恒为空，断言永远假绿）
        String segment = wrapper.getSqlSegment();
        assertTrue(segment.contains("NOT IN"), "终态应下推成 NOT IN，而不是查回内存再过滤");
        Collection<Object> params = wrapper.getParamNameValuePairs().values();
        assertTrue(params.contains(60), "已关闭应被排除");
        assertTrue(params.contains(80), "已取消应被排除");
    }

    @Test
    @DisplayName("TC-TM-060c 列表按 daysLeft 升序，最紧急的排最前")
    void shouldSortByDaysLeft() {
        LocalDate today = LocalDate.now(BIZ_ZONE);
        when(taskMapper.selectList(any())).thenReturn(Arrays.asList(
                task("T3", "RW-20261208-013", "三天后", "1.0").ft(today.plusDays(3)).build(),
                task("T1", "RW-20261208-011", "今天", "1.0").ft(today).build(),
                task("T2", "RW-20261208-012", "明天", "1.0").ft(today.plusDays(1)).build()));

        List<MilestoneItemVO> list = taskQueryService.upcomingMilestones(7).getList();

        assertEquals(Arrays.asList("T1", "T2", "T3"),
                list.stream().map(MilestoneItemVO::getTaskId).collect(Collectors.toList()));
    }

    // ---------------------------------------------------------------- 版本交付统计

    @Test
    @DisplayName("TC-TM-064 year 缺省取当前年，buckets 恒为 12 条且按月份升序")
    void shouldDefaultYearAndFillTwelveBuckets() {
        when(taskMapper.selectList(any())).thenReturn(new ArrayList<>());

        DeliveryStatsVO vo = taskQueryService.deliveryStats(null);

        assertEquals(LocalDate.now(BIZ_ZONE).getYear(), vo.getYear());
        assertEquals(12, vo.getBuckets().size());
        assertEquals(String.format("%04d-01", vo.getYear()), vo.getBuckets().get(0).getMonth());
        assertEquals(String.format("%04d-12", vo.getYear()), vo.getBuckets().get(11).getMonth());
        assertEquals(0, vo.getTotalFtCount());
    }

    @Test
    @DisplayName("TC-TM-065 三日期分落 2 / 5 / 11 月 → 三个桶各 +1，互不干扰")
    void shouldBucketByMilestoneMonth() {
        TaskEntity task = task("T1", "RW-20260210-001", "跨月交付", "3.5")
                .ft(LocalDate.of(2026, 2, 10))
                .release(LocalDate.of(2026, 5, 11))
                .prod(LocalDate.of(2026, 11, 20))
                .build();
        when(taskMapper.selectList(any())).thenReturn(Collections.singletonList(task));

        DeliveryStatsVO vo = taskQueryService.deliveryStats(2026);

        assertBucket(vo, "2026-02", 1, "3.5", 0, "0.0", 0, "0.0");
        assertBucket(vo, "2026-05", 0, "0.0", 1, "3.5", 0, "0.0");
        assertBucket(vo, "2026-11", 0, "0.0", 0, "0.0", 1, "3.5");
        assertEquals(1, vo.getTotalFtCount());
        assertEquals(1, vo.getTotalReleaseCount());
        assertEquals(1, vo.getTotalProdCount());
    }

    @Test
    @DisplayName("TC-TM-065b 同一任务被三列同时命中 → 去重后每个桶只计一次，不重复累加")
    void shouldDeduplicateTaskAcrossThreeQueries() {
        TaskEntity task = task("T1", "RW-20260210-002", "全月都在窗口", "2.0")
                .ft(LocalDate.of(2026, 3, 1))
                .release(LocalDate.of(2026, 3, 2))
                .prod(LocalDate.of(2026, 3, 3))
                .build();
        // 三列查询都返回同一行：若不去重，同月会变成 3 / 3 / 3
        when(taskMapper.selectList(any())).thenReturn(Collections.singletonList(task));

        DeliveryStatsVO vo = taskQueryService.deliveryStats(2026);

        assertBucket(vo, "2026-03", 1, "2.0", 1, "2.0", 1, "2.0");
        assertEquals(1, vo.getTotalFtCount());
        assertEquals(1, vo.getTotalReleaseCount());
        assertEquals(1, vo.getTotalProdCount());
    }

    @Test
    @DisplayName("TC-TM-065c 里程碑跨年（2027-01）不计入 2026 统计")
    void shouldIgnoreDateOutsideYear() {
        TaskEntity task = task("T1", "RW-20261231-001", "跨年任务", "5.0")
                .ft(LocalDate.of(2026, 12, 31))
                .release(LocalDate.of(2027, 1, 5))
                .prod(LocalDate.of(2027, 2, 5))
                .build();
        when(taskMapper.selectList(any())).thenReturn(Collections.singletonList(task));

        DeliveryStatsVO vo = taskQueryService.deliveryStats(2026);

        assertBucket(vo, "2026-12", 1, "5.0", 0, "0.0", 0, "0.0");
        assertBucket(vo, "2026-01", 0, "0.0", 0, "0.0", 0, "0.0");
        assertEquals(0, vo.getTotalReleaseCount(), "2027 年的正式版不进 2026 的桶");
    }

    @Test
    @DisplayName("TC-TM-065d 多任务同月累加：工作量相加、数量计数，精度保留 1 位")
    void shouldSumWorkloadInSameMonth() {
        when(taskMapper.selectList(any())).thenReturn(Arrays.asList(
                task("T1", "RW-20260201-001", "A", "1.5").ft(LocalDate.of(2026, 4, 8)).build(),
                task("T2", "RW-20260201-002", "B", "2.0").ft(LocalDate.of(2026, 4, 9)).build()));

        DeliveryStatsVO vo = taskQueryService.deliveryStats(2026);

        assertBucket(vo, "2026-04", 2, "3.5", 0, "0.0", 0, "0.0");
    }

    @Test
    @DisplayName("TC-TM-065e year 越界（1969 / 3000）报 1001，且不查库")
    void shouldRejectOutOfRangeYear() {
        assertEquals(ErrorCode.PARAM_INVALID.getCode(),
                assertThrows(BizException.class, () -> taskQueryService.deliveryStats(1969)).getCode());
        assertEquals(ErrorCode.PARAM_INVALID.getCode(),
                assertThrows(BizException.class, () -> taskQueryService.deliveryStats(3000)).getCode());
        verify(taskMapper, never()).selectList(any());
    }

    // ---------------------------------------------------------------- 断言与造数

    /**
     * 断言某个月桶的六个数字。
     *
     * @param vo         统计结果
     * @param month      yyyy-MM
     * @param ftCount    功能测试版数量
     * @param ftWorkload 功能测试版工作量
     * @param relCount   正式版数量
     * @param relWorkload 正式版工作量
     * @param prodCount  投产数量
     * @param prodWorkload 投产工作量
     */
    private void assertBucket(DeliveryStatsVO vo, String month, int ftCount, String ftWorkload,
                              int relCount, String relWorkload, int prodCount, String prodWorkload) {
        DeliveryBucketVO bucket = vo.getBuckets().stream()
                .filter(row -> month.equals(row.getMonth()))
                .findFirst()
                .orElseThrow(() -> new AssertionError("缺少月份桶：" + month));
        assertEquals(ftCount, bucket.getFtCount(), month + " 功能测试版数量");
        assertEquals(0, new BigDecimal(ftWorkload).compareTo(bucket.getFtWorkload()), month + " 功能测试版工作量");
        assertEquals(relCount, bucket.getReleaseCount(), month + " 正式版数量");
        assertEquals(0, new BigDecimal(relWorkload).compareTo(bucket.getReleaseWorkload()), month + " 正式版工作量");
        assertEquals(prodCount, bucket.getProdCount(), month + " 投产数量");
        assertEquals(0, new BigDecimal(prodWorkload).compareTo(bucket.getProdWorkload()), month + " 投产工作量");
    }

    private SettingSnapshot snapshot(int nearDays) {
        return new SettingSnapshot(new BigDecimal("1.00"), 1, nearDays, null, null);
    }

    private TaskBuilder task(String id, String taskNo, String name, String workload) {
        return new TaskBuilder(id, taskNo, name, workload);
    }

    /**
     * 任务造数器：只填两个视图会用到的列，其余留空。
     */
    private static final class TaskBuilder {

        private final TaskEntity entity = new TaskEntity();

        private TaskBuilder(String id, String taskNo, String name, String workload) {
            entity.setId(id);
            entity.setTaskNo(taskNo);
            entity.setTaskName(name);
            entity.setWorkload(new BigDecimal(workload));
            entity.setStatus(20);
        }

        private TaskBuilder ft(LocalDate date) {
            entity.setFtDate(date);
            return this;
        }

        private TaskBuilder release(LocalDate date) {
            entity.setReleaseDate(date);
            return this;
        }

        private TaskBuilder prod(LocalDate date) {
            entity.setProdDate(date);
            return this;
        }

        private TaskEntity build() {
            assertNotNull(entity.getId());
            return entity;
        }
    }
}
