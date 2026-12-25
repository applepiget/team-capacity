package com.team.capacity.task;

import com.team.capacity.common.exception.BizException;
import com.team.capacity.common.exception.ErrorCode;
import com.team.capacity.task.domain.TaskStatusMachine;
import com.team.capacity.task.enums.TaskEventEnum;
import com.team.capacity.task.enums.TaskStatusEnum;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 状态机全覆盖测试：8 状态 × 9 事件 = 72 组合逐条断言，不抽样。
 */
class TaskStatusMachineTest {

    /** 状态码，遍历用 */
    private static final int[] ALL_STATUS = {10, 20, 30, 40, 50, 60, 70, 80};

    /** 合法迁移的期望集合：17 条，与设计方案 §2.4 迁移表逐条对应 */
    private static final String[] LEGAL = {
            "10:START:20", "20:SUBMIT_TEST:30", "30:DELIVER_RELEASE:40", "40:GO_LIVE:50", "50:CLOSE:60",
            "10:PAUSE:70", "20:PAUSE:70", "30:PAUSE:70", "40:PAUSE:70",
            "70:RESUME:-1",
            "10:CANCEL:80", "20:CANCEL:80", "30:CANCEL:80", "40:CANCEL:80", "70:CANCEL:80",
            "30:ROLLBACK:20", "40:ROLLBACK:30"
    };

    @Test
    @DisplayName("72 种组合：合法 17 条、非法 55 条")
    void should_only_allow_seventeen_combinations() {
        List<String> legal = new ArrayList<>();
        List<String> illegal = new ArrayList<>();

        for (int status : ALL_STATUS) {
            for (TaskEventEnum event : TaskEventEnum.values()) {
                String key = status + ":" + event.name();
                if (TaskStatusMachine.isLegal(status, event)) {
                    legal.add(key);
                } else {
                    illegal.add(key);
                }
            }
        }

        assertEquals(72, legal.size() + illegal.size(), "组合总数必须是 8×9=72");
        assertEquals(17, legal.size(), "合法迁移必须是 17 条，实际：" + legal);
        assertEquals(55, illegal.size(), "非法组合必须是 55 条");
        assertEquals(LEGAL.length, TaskStatusMachine.allTransitions().size(), "静态表条数与期望不符");

        for (String expected : LEGAL) {
            // LEGAL 是「起点:事件:终点」三段式，此处只比对「起点:事件」两段
            String[] parts = expected.split(":");
            String key = parts[0] + ":" + parts[1];
            assertTrue(legal.contains(key), "期望合法但被判非法：" + expected);
        }
    }

    @Test
    @DisplayName("17 条合法迁移的起点、事件、终点与迁移表一致")
    void should_map_each_legal_transition_to_expected_target() {
        assertTransition(10, TaskEventEnum.START, 20);
        assertTransition(20, TaskEventEnum.SUBMIT_TEST, 30);
        assertTransition(30, TaskEventEnum.DELIVER_RELEASE, 40);
        assertTransition(40, TaskEventEnum.GO_LIVE, 50);
        assertTransition(50, TaskEventEnum.CLOSE, 60);

        assertTransition(10, TaskEventEnum.PAUSE, 70);
        assertTransition(20, TaskEventEnum.PAUSE, 70);
        assertTransition(30, TaskEventEnum.PAUSE, 70);
        assertTransition(40, TaskEventEnum.PAUSE, 70);

        assertTransition(10, TaskEventEnum.CANCEL, 80);
        assertTransition(20, TaskEventEnum.CANCEL, 80);
        assertTransition(30, TaskEventEnum.CANCEL, 80);
        assertTransition(40, TaskEventEnum.CANCEL, 80);
        assertTransition(70, TaskEventEnum.CANCEL, 80);

        assertTransition(30, TaskEventEnum.ROLLBACK, 20);
        assertTransition(40, TaskEventEnum.ROLLBACK, 30);
    }

    @Test
    @DisplayName("非法组合一律 2001，且不产生目标状态")
    void should_reject_illegal_transition_with_2001() {
        for (int status : ALL_STATUS) {
            for (TaskEventEnum event : TaskEventEnum.values()) {
                if (TaskStatusMachine.isLegal(status, event)) {
                    continue;
                }
                BizException ex = assertThrows(BizException.class,
                        () -> TaskStatusMachine.decide(status, event, true, false),
                        "应拒绝但放行：" + status + " " + event);
                assertEquals(ErrorCode.STATUS_INVALID.getCode(), ex.getCode(),
                        "非法迁移错误码必须是 2001：" + status + " " + event);
            }
        }
    }

    @Test
    @DisplayName("终态 60/80 没有任何出边")
    void terminal_status_should_have_no_outgoing_transition() {
        for (TaskEventEnum event : TaskEventEnum.values()) {
            assertFalse(TaskStatusMachine.isLegal(60, event), "已关闭不应有出边：" + event);
            assertFalse(TaskStatusMachine.isLegal(80, event), "已取消不应有出边：" + event);
        }
    }

    @Test
    @DisplayName("已投产 50 不允许暂停")
    void live_status_should_not_be_pausable() {
        assertFalse(TaskStatusMachine.isLegal(50, TaskEventEnum.PAUSE));
        BizException ex = assertThrows(BizException.class,
                () -> TaskStatusMachine.decide(50, TaskEventEnum.PAUSE, true, false));
        assertEquals(ErrorCode.STATUS_INVALID.getCode(), ex.getCode());
    }

    @Test
    @DisplayName("主链不可跳级：10 不能直接交付正式版")
    void should_not_skip_main_chain() {
        assertFalse(TaskStatusMachine.isLegal(10, TaskEventEnum.DELIVER_RELEASE));
        assertFalse(TaskStatusMachine.isLegal(10, TaskEventEnum.GO_LIVE));
        assertFalse(TaskStatusMachine.isLegal(20, TaskEventEnum.DELIVER_RELEASE));
    }

    @Test
    @DisplayName("prev_status 只由 PAUSE 写、只由 RESUME 清")
    void only_pause_writes_and_only_resume_clears_prev_status() {
        for (TaskStatusMachine.Transition t : TaskStatusMachine.allTransitions()) {
            boolean isPause = t.getEvent() == TaskEventEnum.PAUSE;
            boolean isResume = t.getEvent() == TaskEventEnum.RESUME;
            assertTrue(isPause == t.isWritePrevStatus(),
                    "仅 PAUSE 应写 prev_status，异常项：" + t.getFrom() + " " + t.getEvent());
            assertTrue(isResume == t.isClearPrevStatus(),
                    "仅 RESUME 应清 prev_status，异常项：" + t.getFrom() + " " + t.getEvent());
            assertTrue(isResume == t.isBackToPrevStatus(),
                    "仅 RESUME 的目标是 prev_status，异常项：" + t.getFrom() + " " + t.getEvent());
        }
    }

    @Test
    @DisplayName("RESUME 按 prev_status 回到暂停前状态；prev_status 缺失抛 2001")
    void resume_should_return_to_prev_status() {
        TaskStatusMachine.Transition resume = TaskStatusMachine.decide(70, TaskEventEnum.RESUME, true, false);
        assertEquals(TaskStatusEnum.DEVELOPING, resume.targetStatus(20));
        assertEquals(TaskStatusEnum.DELIVERED, resume.targetStatus(40));

        BizException ex = assertThrows(BizException.class, () -> resume.targetStatus(null));
        assertEquals(ErrorCode.STATUS_INVALID.getCode(), ex.getCode());
    }

    @Test
    @DisplayName("系统管理员恒可执行；成员仅在本人的开放迁移上可通过")
    void role_matrix_should_follow_owner_allowed_flag() {
        // 系统管理员对全部 17 条合法迁移都放行
        for (TaskStatusMachine.Transition t : TaskStatusMachine.allTransitions()) {
            assertTrue(t.allows(true, false), "系统管理员应始终放行：" + t.getFrom() + " " + t.getEvent());
        }

        // 成员本人：START / SUBMIT_TEST / DELIVER_RELEASE / PAUSE / RESUME 可执行
        assertTrue(TaskStatusMachine.decide(10, TaskEventEnum.START, false, true).allows(false, true));
        assertTrue(TaskStatusMachine.decide(20, TaskEventEnum.SUBMIT_TEST, false, true).allows(false, true));
        assertTrue(TaskStatusMachine.decide(20, TaskEventEnum.PAUSE, false, true).allows(false, true));
        assertTrue(TaskStatusMachine.decide(70, TaskEventEnum.RESUME, false, true).allows(false, true));

        // 成员但对非本人任务：1003，提示「只能操作自己名下的任务」
        BizException notOwner = assertThrows(BizException.class,
                () -> TaskStatusMachine.decide(10, TaskEventEnum.START, false, false));
        assertEquals(ErrorCode.NO_PERMISSION.getCode(), notOwner.getCode());
        assertEquals("只能操作自己名下的任务", notOwner.getMessage());

        // 成员即便是本人，也不能执行仅系统管理员的事件：1003，提示角色无权
        BizException managerOnly = assertThrows(BizException.class,
                () -> TaskStatusMachine.decide(40, TaskEventEnum.GO_LIVE, false, true));
        assertEquals(ErrorCode.NO_PERMISSION.getCode(), managerOnly.getCode());
        assertEquals("当前角色无权执行该操作", managerOnly.getMessage());

        // 只读用户没有参与人身份，任何迁移都不过
        BizException viewer = assertThrows(BizException.class,
                () -> TaskStatusMachine.decide(10, TaskEventEnum.START, false, false));
        assertEquals(ErrorCode.NO_PERMISSION.getCode(), viewer.getCode());
    }

    @Test
    @DisplayName("状态枚举的终态与已排期标记符合口径")
    void status_flags_should_match_capacity_rule() {
        assertTrue(TaskStatusEnum.CLOSED.isTerminal());
        assertTrue(TaskStatusEnum.CANCELLED.isTerminal());
        assertFalse(TaskStatusEnum.PAUSED.isTerminal());

        // 计入已排期：10/20/30/40；50 已投产默认不计入，60/70/80 不计入
        assertTrue(TaskStatusEnum.PENDING.isScheduled());
        assertTrue(TaskStatusEnum.DEVELOPING.isScheduled());
        assertTrue(TaskStatusEnum.TESTING.isScheduled());
        assertTrue(TaskStatusEnum.DELIVERED.isScheduled());
        assertFalse(TaskStatusEnum.LIVE.isScheduled());
        assertFalse(TaskStatusEnum.PAUSED.isScheduled());
        assertFalse(TaskStatusEnum.CLOSED.isScheduled());
        assertFalse(TaskStatusEnum.CANCELLED.isScheduled());
    }

    private void assertTransition(int from, TaskEventEnum event, int expectedTarget) {
        TaskStatusMachine.Transition t = TaskStatusMachine.decide(from, event, true, false);
        assertEquals(TaskStatusEnum.fromValue(expectedTarget), t.targetStatus(null),
                "迁移目标不符：" + from + " " + event);
    }
}
