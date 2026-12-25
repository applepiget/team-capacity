package com.team.capacity.task;

import com.team.capacity.task.domain.TaskStatusResolver;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 任务状态日期判定单测：覆盖里程碑当天/前后一天、缺日期、同日多里程碑、乱序与当天提示。
 */
@DisplayName("M-02 任务状态日期判定")
class TaskStatusResolverTest {

    /** 固定基准日，避免依赖系统时间 */
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 17);

    // ---------------------------------------------------------------- resolve

    @Test
    @DisplayName("投产当天仍保持 40 已交付正式版（不提前归为投产完成），次日 → 50 投产完成")
    void shouldEnterProdOnlyAfterBoundaryDay() {
        LocalDate start = TODAY.minusDays(16);
        LocalDate ft = TODAY.minusDays(7);
        LocalDate release = TODAY.minusDays(2);
        assertEquals(Integer.valueOf(40),
                TaskStatusResolver.resolve(TODAY, start, ft, release, TODAY),
                "投产当天保持已交付正式版，由「今天投产」标签提示");
        assertEquals(Integer.valueOf(50),
                TaskStatusResolver.resolve(TODAY.plusDays(1), start, ft, release, TODAY),
                "过完投产日后进入投产完成");
    }

    @Test
    @DisplayName("边界当天保持上一阶段，次日零点进入下一阶段")
    void shouldAdvanceOnlyAfterBoundaryDay() {
        LocalDate start = LocalDate.of(2026, 12, 10);
        LocalDate ft = LocalDate.of(2026, 12, 15);
        LocalDate release = LocalDate.of(2026, 12, 20);
        LocalDate prod = LocalDate.of(2026, 12, 25);

        assertEquals(Integer.valueOf(10),
                TaskStatusResolver.resolve(start, start, ft, release, prod), "开始当天仍待开始，提示今天开始");
        assertEquals(Integer.valueOf(20),
                TaskStatusResolver.resolve(start.plusDays(1), start, ft, release, prod), "开始次日进入开发中");
        assertEquals(Integer.valueOf(20),
                TaskStatusResolver.resolve(ft, start, ft, release, prod), "提测当天仍开发中，提示今天提测");
        assertEquals(Integer.valueOf(30),
                TaskStatusResolver.resolve(ft.plusDays(1), start, ft, release, prod), "提测次日进入功能测试中");
        assertEquals(Integer.valueOf(30),
                TaskStatusResolver.resolve(release, start, ft, release, prod), "交付当天仍功能测试中，提示今天交付");
        assertEquals(Integer.valueOf(40),
                TaskStatusResolver.resolve(release.plusDays(1), start, ft, release, prod), "交付次日进入已交付正式版");
        assertEquals(Integer.valueOf(40),
                TaskStatusResolver.resolve(prod, start, ft, release, prod), "投产当天仍已交付正式版，提示今天投产");
        assertEquals(Integer.valueOf(50),
                TaskStatusResolver.resolve(prod.plusDays(1), start, ft, release, prod), "投产次日进入投产完成");
    }

    @Test
    @DisplayName("日期全空或全为未来 → 10 待开始")
    void shouldStayPendingWhenNoDateReached() {
        assertEquals(Integer.valueOf(10),
                TaskStatusResolver.resolve(TODAY, null, null, null, null));
        assertEquals(Integer.valueOf(10),
                TaskStatusResolver.resolve(TODAY, TODAY.plusDays(1), TODAY.plusDays(2),
                        TODAY.plusDays(3), TODAY.plusDays(4)));
    }

    @Test
    @DisplayName("缺计划开始日期：测试版本时间未到 → 20 开发中；连测试版本也无 → 10 待开始")
    void shouldTreatMissingPlanStartAsDevelopingBeforeFt() {
        // 缺计划开始、测试版本时间在未来 → 开发中（导入任务回填计划开始已取消）
        assertEquals(Integer.valueOf(20),
                TaskStatusResolver.resolve(TODAY, null, TODAY.plusDays(5), TODAY.plusDays(10), TODAY.plusDays(15)));
        // 提测当天仍未进入功能测试，仍开发中（提示今天提测）
        assertEquals(Integer.valueOf(20),
                TaskStatusResolver.resolve(TODAY, null, TODAY, TODAY.plusDays(10), TODAY.plusDays(15)));
        // 提测次日 → 功能测试中
        assertEquals(Integer.valueOf(30),
                TaskStatusResolver.resolve(TODAY.plusDays(1), null, TODAY, TODAY.plusDays(10), TODAY.plusDays(15)));
        // 只有投产日、无计划开始也无测试版本 → 仍待开始
        assertEquals(Integer.valueOf(10),
                TaskStatusResolver.resolve(TODAY, null, null, null, TODAY.plusDays(5)));
    }

    @Test
    @DisplayName("缺日期允许跳级：缺 ftDate → 20/40；缺 prodDate → 最高 40；只填投产日 → 次日才投产完成")
    void shouldSkipMissingMilestones() {
        // 缺 ftDate：开始日已过、交付日未过 → 开发中；交付次日直接已交付正式版
        assertEquals(Integer.valueOf(20),
                TaskStatusResolver.resolve(TODAY, TODAY.minusDays(1), null, TODAY.plusDays(2), TODAY.plusDays(5)));
        assertEquals(Integer.valueOf(20),
                TaskStatusResolver.resolve(TODAY, TODAY.minusDays(1), null, TODAY, TODAY.plusDays(5)));
        assertEquals(Integer.valueOf(40),
                TaskStatusResolver.resolve(TODAY, TODAY.minusDays(1), null, TODAY.minusDays(1), TODAY.plusDays(5)));

        // 缺 prodDate：永不自动变投产完成
        assertEquals(Integer.valueOf(40),
                TaskStatusResolver.resolve(TODAY, TODAY.minusDays(10), TODAY.minusDays(5),
                        TODAY.minusDays(1), null));

        // 只填投产日：投产前待开始，投产当天仍待开始（提示今天投产），次日才投产完成
        assertEquals(Integer.valueOf(10),
                TaskStatusResolver.resolve(TODAY, null, null, null, TODAY.plusDays(1)));
        assertEquals(Integer.valueOf(10),
                TaskStatusResolver.resolve(TODAY, null, null, null, TODAY));
        assertEquals(Integer.valueOf(50),
                TaskStatusResolver.resolve(TODAY.plusDays(1), null, null, null, TODAY));
    }

    @Test
    @DisplayName("同日多里程碑当天不提前升级，次日取最高阶段；日期乱序按最高已过完节点")
    void shouldTakeHighestStageAfterBoundaryDayOrUnordered() {
        assertEquals(Integer.valueOf(50),
                TaskStatusResolver.resolve(TODAY, TODAY.minusDays(1), TODAY.minusDays(1),
                        TODAY.minusDays(1), TODAY.minusDays(1)), "四节点同为昨天 → 全部已过完，投产完成");
        assertEquals(Integer.valueOf(20),
                TaskStatusResolver.resolve(TODAY, TODAY.minusDays(5), TODAY, null, null), "提测与开始同日当天 → 仍开发中");
        assertEquals(Integer.valueOf(30),
                TaskStatusResolver.resolve(TODAY.plusDays(1), TODAY.minusDays(5), TODAY, null, null), "次日 → 功能测试中");

        // 乱序：计划开始晚于提测，但提测昨天已过 → 按最高已过完节点
        assertEquals(Integer.valueOf(30),
                TaskStatusResolver.resolve(TODAY, TODAY.plusDays(3), TODAY.minusDays(1), TODAY.plusDays(5),
                        TODAY.plusDays(10)));
    }

    // ---------------------------------------------------------------- hintOf

    @Test
    @DisplayName("当天提示：按投产 → 交付 → 提测 → 开始的优先级只返回一条")
    void shouldReturnHintByPriority() {
        LocalDate start = TODAY.minusDays(8);
        LocalDate ft = TODAY.minusDays(4);
        LocalDate release = TODAY.minusDays(2);
        LocalDate prod = TODAY.plusDays(2);

        assertEquals("今天开始", TaskStatusResolver.hintOf(TODAY, TODAY, ft, release, prod, 20));
        assertEquals("今天提测", TaskStatusResolver.hintOf(TODAY, start, TODAY, release, prod, 30));
        assertEquals("今天交付", TaskStatusResolver.hintOf(TODAY, start, ft, TODAY, prod, 40));
        assertEquals("今天投产", TaskStatusResolver.hintOf(TODAY, start, ft, release, TODAY, 50));

        // 同日多边界取最高阶段
        assertEquals("今天投产", TaskStatusResolver.hintOf(TODAY, start, TODAY, TODAY, TODAY, 50));
        assertEquals("今天交付", TaskStatusResolver.hintOf(TODAY, start, TODAY, TODAY, prod, 40));
    }

    @Test
    @DisplayName("非当天提示为 null；人工干预状态 60/70/80 不提示")
    void shouldReturnNullWhenNotTodayOrManual() {
        assertNull(TaskStatusResolver.hintOf(TODAY, TODAY.plusDays(1), TODAY.plusDays(2),
                TODAY.plusDays(3), TODAY.plusDays(4), 10));
        assertNull(TaskStatusResolver.hintOf(TODAY, TODAY, TODAY, TODAY, TODAY, 70));
        assertNull(TaskStatusResolver.hintOf(TODAY, TODAY, TODAY, TODAY, TODAY, 60));
        assertNull(TaskStatusResolver.hintOf(TODAY, TODAY, TODAY, TODAY, TODAY, 80));
        assertNull(TaskStatusResolver.hintOf(null, TODAY, TODAY, TODAY, TODAY, 50));
    }

    // ---------------------------------------------------------------- isManual

    @Test
    @DisplayName("人工状态仅 60/70/80；10~50 均参与自动计算")
    void shouldIdentifyManualStatuses() {
        assertTrue(TaskStatusResolver.isManual(60));
        assertTrue(TaskStatusResolver.isManual(70));
        assertTrue(TaskStatusResolver.isManual(80));
        assertFalse(TaskStatusResolver.isManual(10));
        assertFalse(TaskStatusResolver.isManual(20));
        assertFalse(TaskStatusResolver.isManual(30));
        assertFalse(TaskStatusResolver.isManual(40));
        assertFalse(TaskStatusResolver.isManual(50));
        assertFalse(TaskStatusResolver.isManual(null));
    }
}
