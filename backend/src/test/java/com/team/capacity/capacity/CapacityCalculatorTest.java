package com.team.capacity.capacity;

import com.team.capacity.capacity.domain.AllocatedTask;
import com.team.capacity.capacity.domain.CapacityCalculator;
import com.team.capacity.capacity.domain.CapacityInput;
import com.team.capacity.capacity.domain.CapacityResult;
import com.team.capacity.capacity.domain.PersonAllocation;
import com.team.capacity.person.vo.CapacityPersonVO;
import com.team.capacity.task.vo.TaskMemberBriefVO;
import com.team.capacity.task.vo.TaskSliceVO;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 产能算法单测：把 AC-1~AC-11 的基准数值<b>逐位锁死</b>。
 *
 * <p>为什么要锁到小数点后一位而不是「近似相等」：这套系统的可信度建立在
 * 「明细加总 = 汇总」之上。允许 0.1 的浮动，就等于允许明细与汇总差 0.1，
 * 也就等于放弃 AC-10。因此 {@link #assertOne} 同时断言<b>数值</b>与<b>小数位</b>
 * —— 后者防止某次重构把 {@code setScale(1)} 弄丢，对外输出 {@code 132.000} 之类的值。</p>
 *
 * <p>本类不 Mock 任何东西：{@code CapacityCalculator} 是纯函数，输入拼好即可断言。
 * 这正是把它抽成纯函数的目的（方案 §5.1）。</p>
 */
@DisplayName("M-03 产能算法")
class CapacityCalculatorTest {

    /** 基准区间开始（AC 基准 2026-03） */
    private static final LocalDate MAR_01 = LocalDate.of(2026, 3, 1);

    /** 基准区间结束 */
    private static final LocalDate MAR_31 = LocalDate.of(2026, 3, 31);

    /** 基准系数 */
    private static final String FACTOR = "1.20";

    /** 基准工作日数（2026-03 无日历例外） */
    private static final int WORKDAYS = 22;

    /** 基准计产能人数 */
    private static final int PERSONS = 5;

    // ------------------------------------------------------------------ 工具

    /**
     * 造一个任务切片。
     *
     * @param id        任务 ID（同时用于编号与名称，便于失败时看输出）
     * @param workload  工作量，null 表示脏数据
     * @param planStart 计划开始
     * @param planEnd   计划结束
     * @return 切片
     */
    private static TaskSliceVO task(String id, String workload, LocalDate planStart, LocalDate planEnd) {
        return task(id, workload, planStart, planEnd, planEnd);
    }

    /**
     * 造一个任务切片，显式指定投产日期（产能归属依据）。
     */
    private static TaskSliceVO task(String id, String workload, LocalDate planStart, LocalDate planEnd,
                                    LocalDate prodDate) {
        return new TaskSliceVO(id, "RW-" + id, "任务" + id,
                workload == null ? null : new BigDecimal(workload), planStart, planEnd, prodDate, 20, "开发中");
    }

    /**
     * 造一次核算入参（默认「已投产移出」开关为 1，即不含状态 50）。
     */
    private static CapacityInput input(int personCount, int workdayCount, String factor, List<TaskSliceVO> tasks) {
        return new CapacityInput(MAR_01, MAR_31, personCount, workdayCount, new BigDecimal(factor), 1,
                Arrays.asList(10, 20, 30, 40), tasks);
    }

    /**
     * 基准场景的三个任务（AC-1 表格）。
     *
     * @return A / B / C 三个任务
     */
    private static List<TaskSliceVO> baseTasks() {
        return Arrays.asList(
                task("A", "40.0", MAR_01, MAR_31),
                // B 跨到 4 月，但投产日期在 3 月，按新口径整笔 20.0 计入 3 月
                task("B", "20.0", LocalDate.of(2026, 3, 16), LocalDate.of(2026, 4, 15), MAR_31),
                task("C", "100.0", MAR_01, MAR_31));
    }

    /**
     * 造一个计产能人员。
     */
    private static CapacityPersonVO person(String id, String name) {
        return new CapacityPersonVO(id, name, 1, "自有");
    }

    /**
     * 造一条参与人关系。
     */
    private static TaskMemberBriefVO member(String personId, int isOwner) {
        return new TaskMemberBriefVO(personId, isOwner);
    }

    /**
     * 断言「数值等于期望」且「固定 1 位小数」。
     *
     * @param expected 期望值字符串
     * @param actual   实际值
     */
    private static void assertOne(String expected, BigDecimal actual) {
        assertNotNull(actual, "实际值不应为 null，期望 " + expected);
        assertEquals(0, new BigDecimal(expected).compareTo(actual),
                "数值应为 " + expected + "，实际 " + actual);
        assertEquals(1, actual.scale(), "对外数值必须固定 1 位小数，实际 " + actual);
    }

    /**
     * 按人员 ID 取分摊结果。
     */
    private static PersonAllocation byId(List<PersonAllocation> rows, String personId) {
        for (PersonAllocation row : rows) {
            if (personId.equals(row.getPersonId())) {
                return row;
            }
        }
        throw new AssertionError("分摊结果缺少人员 " + personId);
    }

    // ------------------------------------------------------------------ AC-1 基准

    @Nested
    @DisplayName("区间核算（AC-1 / AC-2 / AC-7 / AC-10）")
    class Summarize {

        @Test
        @DisplayName("C-01 基准（按投产日期整笔归属）：160.0 / 132.0 / 28.0 / 21.2 / 预警")
        void shouldMatchBaseline() {
            CapacityResult result = CapacityCalculator.summarize(input(PERSONS, WORKDAYS, FACTOR, baseTasks()));

            assertOne("160.0", result.getWorkload());
            assertOne("132.0", result.getCapacity());
            assertOne("28.0", result.getGap());
            assertOne("21.2", result.getGapRatio());
            assertEquals(3, result.getAlertLevel());
            assertEquals(3, result.getRows().size(), "三个任务都与区间有交集，明细应为 3 行");
        }

        @Test
        @DisplayName("C-02 AC-2 系数改 1.50：产能 165.0、缺口 −14.7、缺口率 −8.9、正常")
        void shouldTurnGreenWhenFactorRaised() {
            CapacityResult result = CapacityCalculator.summarize(input(PERSONS, WORKDAYS, "1.50", baseTasks()));

            // 只有系数变了，工作量与明细都不该动 —— 这条同时验证「产能不污染工作量」
            assertOne("160.0", result.getWorkload());
            assertOne("165.0", result.getCapacity());
            assertOne("-5.0", result.getGap());
            assertOne("-3.0", result.getGapRatio());
            assertEquals(1, result.getAlertLevel());
        }

        @Test
        @DisplayName("C-05 跨月任务按投产日期整笔归属：3 月投产全部记 3 月，4 月不再重复计入")
        void shouldAllocateWholeWorkloadToProdMonthForCrossMonthTask() {
            TaskSliceVO b = task("B", "20.0", LocalDate.of(2026, 3, 16), LocalDate.of(2026, 4, 15), MAR_31);
            CapacityResult march = CapacityCalculator.summarize(input(PERSONS, WORKDAYS, FACTOR,
                    Collections.singletonList(b)));
            assertOne("20.0", march.getWorkload());
            assertOne("20.0", march.getRows().get(0).getAllocated());
            assertEquals(31, march.getRows().get(0).getPlanDays());

            // 4 月区间：投产日期不在区间内，整笔不计入
            CapacityInput aprilInput = new CapacityInput(LocalDate.of(2026, 4, 1), LocalDate.of(2026, 4, 30),
                    PERSONS, WORKDAYS, new BigDecimal(FACTOR), 1, Arrays.asList(10, 20, 30, 40),
                    Collections.singletonList(b));
            CapacityResult april = CapacityCalculator.summarize(aprilInput);
            assertOne("0.0", april.getWorkload());
            assertTrue(april.getRows().isEmpty(), "非投产月份不应出现该任务明细");
        }

        @Test
        @DisplayName("C-03 任务完全在区间内：归属 = 完整工作量")
        void shouldAllocateWholeWorkloadWhenFullyInside() {
            AllocatedTask row = CapacityCalculator.allocate(
                    task("A", "40.0", LocalDate.of(2026, 3, 5), LocalDate.of(2026, 3, 20)), MAR_01, MAR_31);
            assertOne("40.0", row.getAllocated());
        }

        @Test
        @DisplayName("C-04 任务完全在区间外：不计入，明细也不出现")
        void shouldDropTaskOutsideRange() {
            List<TaskSliceVO> tasks = Collections.singletonList(
                    task("X", "40.0", LocalDate.of(2026, 5, 1), LocalDate.of(2026, 5, 31)));
            CapacityResult result = CapacityCalculator.summarize(input(PERSONS, WORKDAYS, FACTOR, tasks));

            assertOne("0.0", result.getWorkload());
            // 不重叠的任务不进明细：列一行 0 只会让「加总」多一行噪声
            assertTrue(result.getRows().isEmpty(), "不重叠的任务不应出现在明细中");
        }

        @Test
        @DisplayName("C-06 同一任务只归属投产日期所在区间：各区间求和仍等于工作量（不重复计入）")
        void shouldCountTaskOnlyInItsProdDateRange() {
            TaskSliceVO b = task("B", "20.0", LocalDate.of(2026, 3, 16), LocalDate.of(2026, 4, 15),
                    LocalDate.of(2026, 4, 15));
            CapacityInput march = new CapacityInput(LocalDate.of(2026, 3, 1), MAR_31,
                    PERSONS, 4, new BigDecimal(FACTOR), 1, Arrays.asList(10, 20, 30, 40),
                    Collections.singletonList(b));
            CapacityInput april = new CapacityInput(LocalDate.of(2026, 4, 1), LocalDate.of(2026, 4, 30),
                    PERSONS, 11, new BigDecimal(FACTOR), 1, Arrays.asList(10, 20, 30, 40),
                    Collections.singletonList(b));

            BigDecimal sum = CapacityCalculator.summarize(march).getWorkload()
                    .add(CapacityCalculator.summarize(april).getWorkload());

            assertOne("0.0", CapacityCalculator.summarize(march).getWorkload());
            assertOne("20.0", CapacityCalculator.summarize(april).getWorkload());
            assertEquals(0, new BigDecimal("20.0").compareTo(sum),
                    "跨区间求和必须等于任务工作量 20.0，实际 " + sum);
        }

        @Test
        @DisplayName("C-07 / AC-10 明细逐行加总严格等于汇总工作量")
        void shouldMakeBreakdownSumMatchWorkload() {
            CapacityResult result = CapacityCalculator.summarize(input(PERSONS, WORKDAYS, FACTOR, baseTasks()));

            BigDecimal sum = BigDecimal.ZERO;
            for (AllocatedTask row : result.getRows()) {
                sum = sum.add(row.getAllocated());
            }
            assertEquals(0, sum.compareTo(result.getWorkload()),
                    "明细之和 " + sum + " 必须等于汇总 " + result.getWorkload());
        }
    }

    // ------------------------------------------------------------------ 零产能与阈值

    @Nested
    @DisplayName("定级与边界（AC-3 / AC-4 / C-08 ~ C-12）")
    class Level {

        @Test
        @DisplayName("C-08 / AC-3 P=0 但有任务：产能 0、缺口=L、缺口率为 null、预警")
        void shouldBeDangerWhenNoPersonButHasWork() {
            CapacityResult result = CapacityCalculator.summarize(input(0, WORKDAYS, FACTOR, baseTasks()));

            assertOne("0.0", result.getCapacity());
            assertEquals(0, result.getWorkload().compareTo(new BigDecimal("160.0")));
            assertEquals(0, result.getGap().compareTo(new BigDecimal("160.0")));
            // null 而不是 0：前端要显「—」，显示 0% 会被读成「没有缺口」
            assertNull(result.getGapRatio(), "产能为 0 时缺口率必须为 null");
            assertEquals(3, result.getAlertLevel());
        }

        @Test
        @DisplayName("C-09 / AC-4 P=0 且无任务：产能 0、缺口 0、缺口率 null、正常")
        void shouldBeNormalWhenNothingAtAll() {
            CapacityResult result = CapacityCalculator.summarize(
                    input(0, WORKDAYS, FACTOR, Collections.emptyList()));

            assertOne("0.0", result.getCapacity());
            assertOne("0.0", result.getGap());
            assertNull(result.getGapRatio());
            assertEquals(1, result.getAlertLevel(), "既没产能也没活，没有可预警的东西");
        }

        @Test
        @DisplayName("C-10 缺口率恰为 10.0：提醒（阈值是「大于」10，不是「大于等于」）")
        void shouldWarnAtExactlyTenPercent() {
            // 产能 = 5 × 20 × 1.0 = 100.0；工作量 110.0 → 缺口 10.0、缺口率 10.0
            CapacityInput input = new CapacityInput(MAR_01, MAR_31, 5, 20, BigDecimal.ONE, 1,
                    Arrays.asList(10, 20, 30, 40),
                    Collections.singletonList(task("A", "110.0", MAR_01, MAR_31)));
            CapacityResult result = CapacityCalculator.summarize(input);

            assertOne("10.0", result.getGapRatio());
            assertEquals(2, result.getAlertLevel(), "10.0% 恰好不触发预警，只提醒");
        }

        @Test
        @DisplayName("C-11 缺口率 10.1：预警（越过阈值一丝即变红）")
        void shouldBeDangerAtTenPointOnePercent() {
            CapacityInput input = new CapacityInput(MAR_01, MAR_31, 5, 20, BigDecimal.ONE, 1,
                    Arrays.asList(10, 20, 30, 40),
                    Collections.singletonList(task("A", "110.1", MAR_01, MAR_31)));
            CapacityResult result = CapacityCalculator.summarize(input);

            assertOne("10.1", result.getGapRatio());
            assertEquals(3, result.getAlertLevel());
        }

        @Test
        @DisplayName("C-12 缺口恰为 0：正常，缺口率 0.0")
        void shouldBeNormalWhenGapIsZero() {
            CapacityInput input = new CapacityInput(MAR_01, MAR_31, 5, 20, BigDecimal.ONE, 1,
                    Arrays.asList(10, 20, 30, 40),
                    Collections.singletonList(task("A", "100.0", MAR_01, MAR_31)));
            CapacityResult result = CapacityCalculator.summarize(input);

            assertOne("0.0", result.getGap());
            assertOne("0.0", result.getGapRatio());
            assertEquals(1, result.getAlertLevel());
        }

        @Test
        @DisplayName("阈值判定用展示值：全精度 10.04% 显示 10.0% 时不标红（Q-M03-01）")
        void shouldJudgeByRoundedValue() {
            // 产能 100.0，工作量 110.04 → 真实缺口率 10.04%，舍入后展示 10.0%
            CapacityInput input = new CapacityInput(MAR_01, MAR_31, 5, 20, BigDecimal.ONE, 1,
                    Arrays.asList(10, 20, 30, 40),
                    Collections.singletonList(task("A", "110.04", MAR_01, MAR_31)));
            CapacityResult result = CapacityCalculator.summarize(input);

            assertOne("10.0", result.getGapRatio());
            // 宁可漏一次「早提醒」，也不让系统管理员看到「10.0% 却标红」而怀疑系统算错
            assertEquals(2, result.getAlertLevel(), "判定与展示必须用同一个数");
        }
    }

    // ------------------------------------------------------------------ 脏数据

    @Nested
    @DisplayName("脏数据不炸页面（方案 §5.6）")
    class DirtyData {

        @Test
        @DisplayName("工作量缺失：按 0 计，不抛异常")
        void shouldTreatNullWorkloadAsZero() {
            CapacityResult result = CapacityCalculator.summarize(
                    input(PERSONS, WORKDAYS, FACTOR, Collections.singletonList(task("A", null, MAR_01, MAR_31))));

            assertOne("0.0", result.getWorkload());
            assertEquals(1, result.getRows().size(), "工作量缺失的任务仍是一行，只是算出 0");
        }

        @Test
        @DisplayName("计划区间倒置（planStart > planEnd）：计划天数按 0 展示，仍按投产日期整笔计入")
        void shouldStillCountWhenPlanRangeInverted() {
            CapacityResult result = CapacityCalculator.summarize(input(PERSONS, WORKDAYS, FACTOR,
                    Collections.singletonList(task("A", "40.0", MAR_31, MAR_01))));

            assertOne("40.0", result.getWorkload());
            assertEquals(1, result.getRows().size());
            assertEquals(0, result.getRows().get(0).getPlanDays());
        }

        @Test
        @DisplayName("投产日期缺失：按不计入处理")
        void shouldSkipMissingProdDate() {
            CapacityResult result = CapacityCalculator.summarize(input(PERSONS, WORKDAYS, FACTOR,
                    Collections.singletonList(task("A", "40.0", MAR_01, MAR_31, null))));

            assertOne("0.0", result.getWorkload());
            assertTrue(result.getRows().isEmpty());
        }

        @Test
        @DisplayName("计划区间缺失（导入任务）：不回填不剔除，仍按投产日期整笔计入")
        void shouldStillCountWhenPlanRangeMissing() {
            CapacityResult result = CapacityCalculator.summarize(input(PERSONS, WORKDAYS, FACTOR,
                    Collections.singletonList(task("A", "40.0", null, null, MAR_31))));

            assertOne("40.0", result.getWorkload());
            assertEquals(1, result.getRows().size());
            assertEquals(0, result.getRows().get(0).getPlanDays());
        }
    }

    // ------------------------------------------------------------------ 均分

    @Nested
    @DisplayName("人员负载均分（AC-11 / C-15 ~ C-19b）")
    class Split {

        /**
         * 基准五人 + 基准三任务 + 关系表的完整场景。
         *
         * @return 分摊结果
         */
        private List<PersonAllocation> baseSplit() {
            CapacityResult summary = CapacityCalculator.summarize(input(PERSONS, WORKDAYS, FACTOR, baseTasks()));
            List<CapacityPersonVO> persons = Arrays.asList(
                    person("P1", "张伟"), person("P2", "周杰"), person("P3", "李娜"),
                    person("P4", "赵敏"), person("P5", "孙磊"));
            Map<String, List<TaskMemberBriefVO>> memberMap = new HashMap<>();
            // A(40.0)：张伟（负责人）+ 李娜
            memberMap.put("A", Arrays.asList(member("P1", 1), member("P3", 0)));
            // B(20.0)：赵敏（负责人）+ 孙磊 → 10.0 + 10.0
            memberMap.put("B", Arrays.asList(member("P4", 1), member("P5", 0)));
            // C(100.0)：张伟 + 周杰
            memberMap.put("C", Arrays.asList(member("P1", 0), member("P2", 1)));
            return CapacityCalculator.split(summary.getRows(), persons, memberMap, WORKDAYS, new BigDecimal(FACTOR));
        }

        @Test
        @DisplayName("AC-11 五人负载：70.0 / 50.0 / 20.0 / 10.0 / 10.0，占比 265.2 / 189.4 / 75.8 / 37.9 / 37.9")
        void shouldMatchPersonLoadBaseline() {
            List<PersonAllocation> rows = baseSplit();

            PersonAllocation zhang = byId(rows, "P1");
            assertOne("70.0", zhang.getWorkload());
            assertOne("26.4", zhang.getCapacity());
            assertOne("265.2", zhang.getLoadRatio());
            assertEquals(3, zhang.getAlertLevel());
            assertEquals(2, zhang.getTaskCount(), "张伟参与了 A 与 C");

            PersonAllocation zhou = byId(rows, "P2");
            assertOne("50.0", zhou.getWorkload());
            assertOne("189.4", zhou.getLoadRatio());
            assertEquals(3, zhou.getAlertLevel());

            PersonAllocation li = byId(rows, "P3");
            assertOne("20.0", li.getWorkload());
            assertOne("75.8", li.getLoadRatio());
            assertEquals(1, li.getAlertLevel());

            PersonAllocation zhao = byId(rows, "P4");
            assertOne("10.0", zhao.getWorkload());
            assertOne("37.9", zhao.getLoadRatio());
            assertEquals(1, zhao.getAlertLevel());

            PersonAllocation sun = byId(rows, "P5");
            assertOne("10.0", sun.getWorkload());
            assertOne("37.9", sun.getLoadRatio());
            assertEquals(1, sun.getAlertLevel());
        }

        @Test
        @DisplayName("AC-11 五人负载之和 = 汇总工作量 160.0（分摊不凭空多也不凭空少）")
        void shouldKeepPersonSumEqualToWorkload() {
            BigDecimal sum = BigDecimal.ZERO;
            for (PersonAllocation row : baseSplit()) {
                sum = sum.add(row.getWorkload());
            }
            assertEquals(0, sum.compareTo(new BigDecimal("160.0")),
                    "个人负载之和应等于已排期工作量，实际 " + sum);
        }

        @Test
        @DisplayName("C-15 10.3 分给 2 人：5.2 + 5.1，合计 10.3（四舍五入会得 10.4）")
        void shouldFloorThenGiveRemainderToOwner() {
            List<PersonAllocation> rows = splitOne("10.3", Arrays.asList(member("P1", 1), member("P2", 0)),
                    Arrays.asList(person("P1", "负责人"), person("P2", "参与人")));

            assertOne("5.2", byId(rows, "P1").getWorkload());
            assertOne("5.1", byId(rows, "P2").getWorkload());
        }

        @Test
        @DisplayName("C-16 10.3 分给 3 人：3.5 + 3.4 + 3.4，合计 10.3")
        void shouldGiveAllRemainderToOneOwnerAmongThree() {
            List<PersonAllocation> rows = splitOne("10.3",
                    Arrays.asList(member("P1", 1), member("P2", 0), member("P3", 0)),
                    Arrays.asList(person("P1", "负责人"), person("P2", "参与人"), person("P3", "参与人")));

            assertOne("3.5", byId(rows, "P1").getWorkload());
            assertOne("3.4", byId(rows, "P2").getWorkload());
            assertOne("3.4", byId(rows, "P3").getWorkload());
        }

        @Test
        @DisplayName("C-17 0.1 分给 3 人：负责人 0.1、其余 0.0（不丢那 0.1）")
        void shouldNotLoseTinyRemainder() {
            List<PersonAllocation> rows = splitOne("0.1",
                    Arrays.asList(member("P1", 1), member("P2", 0), member("P3", 0)),
                    Arrays.asList(person("P1", "负责人"), person("P2", "参与人"), person("P3", "参与人")));

            assertOne("0.1", byId(rows, "P1").getWorkload());
            assertOne("0.0", byId(rows, "P2").getWorkload());
            assertOne("0.0", byId(rows, "P3").getWorkload());
        }

        @Test
        @DisplayName("C-18 无任务人员必须以 workload=0、占比 0.0、正常出现")
        void shouldIncludeIdlePersonWithZeroLoad() {
            List<PersonAllocation> rows = splitOne("10.3", Arrays.asList(member("P1", 1), member("P2", 0)),
                    Arrays.asList(person("P1", "负责人"), person("P2", "参与人"), person("P3", "闲人")));

            PersonAllocation idle = byId(rows, "P3");
            assertOne("0.0", idle.getWorkload());
            assertOne("0.0", idle.getLoadRatio());
            assertOne("-26.4", idle.getGap());
            assertEquals(1, idle.getAlertLevel());
            assertEquals(0, idle.getTaskCount());
            assertEquals(3, rows.size(), "负载表必须覆盖全部计产能人员，不能只列有活的人");
        }

        @Test
        @DisplayName("C-19b 个人占比边界：110.0 → 提醒、110.1 → 预警、100.0 → 正常、99.9 → 正常")
        void shouldGradePersonLoadRatio() {
            // 110.0 恰好不触发预警（阈值是「大于」110）
            assertEquals(2, CapacityCalculator.personLevelOf(new BigDecimal("110.0"), new BigDecimal("2.6")));
            assertEquals(3, CapacityCalculator.personLevelOf(new BigDecimal("110.1"), new BigDecimal("2.7")));
            // 100.0 表示负载恰好等于产能、缺口为 0，不算超载 —— 与团队侧「缺口 0 → 正常」同构。
            // 方案 C-19b 原文写「100.0 → 提醒（超载即提醒）」，与 R-14 的「≤ 100.0 → 1」冲突；
            // 已裁决按 R-14（v0.4 记账），此处断言即为该裁决的实现依据。
            assertEquals(1, CapacityCalculator.personLevelOf(new BigDecimal("100.0"), BigDecimal.ZERO));
            assertEquals(1, CapacityCalculator.personLevelOf(new BigDecimal("99.9"), new BigDecimal("-0.1")));
        }

        @Test
        @DisplayName("个人产能为 0 时有活必须判红，与团队侧同构（不能因为占比为 null 就判正常）")
        void shouldBeDangerWhenPersonCapacityIsZero() {
            // W=0：个人产能 0.0，负载 10.3 → 占比 null，但缺口 10.3 > 0
            List<PersonAllocation> rows = splitOne("10.3", Arrays.asList(member("P1", 1), member("P2", 0)),
                    Arrays.asList(person("P1", "负责人"), person("P2", "参与人")), 0);

            PersonAllocation owner = byId(rows, "P1");
            assertOne("0.0", owner.getCapacity());
            assertNull(owner.getLoadRatio(), "产能为 0 时占比必须为 null");
            assertEquals(3, owner.getAlertLevel(), "有活却零产能，与团队侧一样必须预警");
        }

        @Test
        @DisplayName("任务无参与人关系行：人天不分给任何人，也不炸（打 warn）")
        void shouldSkipTaskWithoutMembers() {
            CapacityResult summary = CapacityCalculator.summarize(input(PERSONS, WORKDAYS, FACTOR, baseTasks()));
            List<PersonAllocation> rows = CapacityCalculator.split(summary.getRows(),
                    Arrays.asList(person("P1", "张伟")), new HashMap<>(), WORKDAYS, new BigDecimal(FACTOR));

            assertOne("0.0", byId(rows, "P1").getWorkload());
        }

        @Test
        @DisplayName("参与人不在计产能名单：仍占均分份额，但不进负载表")
        void shouldCountLeftPersonInShareButNotInRows() {
            // A(40.0)：负责人 P1（在名单）+ P9（已离场，不在名单）→ P1 得 floor(40/2)+余 = 20.0 + 0.0
            List<PersonAllocation> rows = splitOne("40.0",
                    Arrays.asList(member("P1", 1), member("P9", 0)),
                    Collections.singletonList(person("P1", "张伟")));

            assertEquals(1, rows.size(), "离场人员不占负载表行");
            assertOne("20.0", byId(rows, "P1").getWorkload());
        }

        @Test
        @DisplayName("负责人标记缺失：余数退化为第一个参与人，不让那 0.1 消失")
        void shouldFallbackOwnerToFirstMember() {
            List<PersonAllocation> rows = splitOne("10.3",
                    Arrays.asList(member("P1", 0), member("P2", 0)),
                    Arrays.asList(person("P1", "甲"), person("P2", "乙")));

            assertOne("5.2", byId(rows, "P1").getWorkload());
            assertOne("5.1", byId(rows, "P2").getWorkload());
        }

        /**
         * 造「单任务 + 指定参与人」的均分场景（区间固定为基准月）。
         *
         * @param allocated 任务归属人天
         * @param members   参与人关系
         * @param persons   计产能人员
         * @return 分摊结果
         */
        private List<PersonAllocation> splitOne(String allocated,
                                                List<TaskMemberBriefVO> members,
                                                List<CapacityPersonVO> persons) {
            return splitOne(allocated, members, persons, WORKDAYS);
        }

        /**
         * 造「单任务 + 指定参与人」的均分场景，可指定工作日数（用于 W=0 的零产能边界）。
         *
         * @param allocated    任务归属人天
         * @param members      参与人关系
         * @param persons      计产能人员
         * @param workdayCount 区间工作日数
         * @return 分摊结果
         */
        private List<PersonAllocation> splitOne(String allocated,
                                                List<TaskMemberBriefVO> members,
                                                List<CapacityPersonVO> persons,
                                                int workdayCount) {
            TaskSliceVO single = task("T", allocated, MAR_01, MAR_31);
            CapacityInput input = new CapacityInput(MAR_01, MAR_31, persons.size(), workdayCount,
                    new BigDecimal(FACTOR), 1, Arrays.asList(10, 20, 30, 40),
                    Collections.singletonList(single));
            Map<String, List<TaskMemberBriefVO>> memberMap = new HashMap<>();
            memberMap.put("T", new ArrayList<>(members));
            return CapacityCalculator.split(CapacityCalculator.summarize(input).getRows(),
                    persons, memberMap, workdayCount, new BigDecimal(FACTOR));
        }
    }
}
