package com.team.capacity.task;

import com.team.capacity.common.exception.BizException;
import com.team.capacity.task.domain.TaskMemberAssembler;
import com.team.capacity.task.dto.TaskMemberDTO;
import com.team.capacity.task.entity.TaskMemberEntity;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 参与人装配：开发任务（devTask）规范化、长度校验与差量更新。
 */
class TaskMemberAssemblerTest {

    @Test
    @DisplayName("开发任务去空白；为空时落空串；超过 500 字抛 2002")
    void shouldNormalizeDevTask() {
        TaskMemberDTO member = new TaskMemberDTO();
        member.setPersonId(" p1 ");
        member.setIsOwner(1);
        member.setDevTask("  负责接口联调  ");
        List<TaskMemberDTO> list = TaskMemberAssembler.normalize(Collections.singletonList(member));
        assertEquals("p1", list.get(0).getPersonId());
        assertEquals("负责接口联调", list.get(0).getDevTask());

        TaskMemberDTO blank = new TaskMemberDTO();
        blank.setPersonId("p2");
        blank.setIsOwner(0);
        blank.setDevTask(null);
        assertEquals("", TaskMemberAssembler.normalize(Collections.singletonList(blank)).get(0).getDevTask());

        TaskMemberDTO tooLong = new TaskMemberDTO();
        tooLong.setPersonId("p3");
        tooLong.setDevTask(repeat(501));
        BizException ex = assertThrows(BizException.class,
                () -> TaskMemberAssembler.normalize(Collections.singletonList(tooLong)));
        assertEquals("开发任务不能超过500字", ex.getMessage());
    }

    @Test
    @DisplayName("差量比对：仅开发任务变化时也生成更新行，并保留 isOwner")
    void shouldDiffDevTask() {
        TaskMemberEntity old = new TaskMemberEntity();
        old.setId("m1");
        old.setTaskId("T1");
        old.setPersonId("p1");
        old.setIsOwner(1);
        old.setDevTask("旧工作");

        TaskMemberDTO incoming = new TaskMemberDTO();
        incoming.setPersonId("p1");
        incoming.setIsOwner(1);
        incoming.setDevTask("新工作");

        TaskMemberAssembler.MemberDiff diff = TaskMemberAssembler.diff(
                new ArrayList<>(Collections.singletonList(old)), Collections.singletonList(incoming));
        assertTrue(diff.getInsertMembers().isEmpty());
        assertTrue(diff.getDeleteRowIds().isEmpty());
        assertEquals(1, diff.getUpdates().size());
        TaskMemberEntity update = diff.getUpdates().get(0);
        assertEquals("m1", update.getId());
        assertEquals(1, update.getIsOwner());
        assertEquals("新工作", update.getDevTask());

        TaskMemberDTO same = new TaskMemberDTO();
        same.setPersonId("p1");
        same.setIsOwner(1);
        same.setDevTask("旧工作");
        assertTrue(TaskMemberAssembler.diff(new ArrayList<>(Collections.singletonList(old)),
                Collections.singletonList(same)).isEmpty());

        // 清空开发任务也视为变化（旧值非空 -> 空串）
        TaskMemberDTO cleared = new TaskMemberDTO();
        cleared.setPersonId("p1");
        cleared.setIsOwner(1);
        cleared.setDevTask("");
        assertFalse(TaskMemberAssembler.diff(new ArrayList<>(Collections.singletonList(old)),
                Collections.singletonList(cleared)).isEmpty());
        assertEquals("", TaskMemberAssembler.diff(new ArrayList<>(Collections.singletonList(old)),
                Collections.singletonList(cleared)).getUpdates().get(0).getDevTask());
    }

    private static String repeat(int length) {
        StringBuilder sb = new StringBuilder(length);
        for (int i = 0; i < length; i++) {
            sb.append('字');
        }
        return sb.toString();
    }
}
