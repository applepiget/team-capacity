package com.team.capacity.task;

import com.team.capacity.common.exception.BizException;
import com.team.capacity.common.exception.ErrorCode;
import com.team.capacity.config.service.ConfigQueryService;
import com.team.capacity.person.service.PersonQueryService;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.team.capacity.task.dto.TaskListQueryDTO;
import com.team.capacity.task.entity.TaskEntity;
import com.team.capacity.task.entity.TaskMemberEntity;
import com.team.capacity.task.mapper.TaskMapper;
import com.team.capacity.task.mapper.TaskMemberMapper;
import com.team.capacity.task.service.impl.TaskQueryServiceImpl;
import com.team.capacity.task.vo.TaskMemberBriefVO;
import com.team.capacity.task.vo.TaskSliceVO;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 任务查询增量单测：覆盖 M-03 依赖的区间切片与参与人批量取数（含分批与空入参）。
 */
@SuppressWarnings({"unchecked", "rawtypes"})
@ExtendWith(MockitoExtension.class)
@DisplayName("M-02 任务查询增量")
class TaskQueryServiceImplTest extends TaskTestSupport {

    @Mock
    private TaskMapper taskMapper;

    @Mock
    private TaskMemberMapper taskMemberMapper;

    @Mock
    private PersonQueryService personQueryService;

    /** 两视图之外的用例用不到配置，但构造器需要它；留 mock 免得 @InjectMocks 注入 null */
    @Mock
    private ConfigQueryService configQueryService;

    @InjectMocks
    private TaskQueryServiceImpl taskQueryService;

    @Test
    @DisplayName("TC-TM-Q01 区间切片：日期缺失抛 1001，不查库")
    void shouldRejectNullRange() {
        BizException e = assertThrows(BizException.class,
                () -> taskQueryService.listByProdDateRange(null, LocalDate.of(2026, 3, 31), Arrays.asList(10, 20)));
        assertEquals(ErrorCode.PARAM_INVALID.getCode(), e.getCode());
        verify(taskMapper, never()).selectList(any());
    }

    @Test
    @DisplayName("TC-TM-Q02 状态集合为空 → 返回空列表且不查库（不写 1=0 之类的空条件）")
    void shouldSkipQueryWhenStatusEmpty() {
        assertTrue(taskQueryService.listByProdDateRange(
                LocalDate.of(2026, 3, 1), LocalDate.of(2026, 3, 31), Collections.emptyList()).isEmpty());
        verify(taskMapper, never()).selectList(any());
    }

    @Test
    @DisplayName("TC-TM-Q03 区间切片按 500 行主键游标分批：500 + 3 行共 2 次查询，结果 503 行")
    void shouldBatchByCursor() {
        when(taskMapper.selectList(any())).thenReturn(batch(0, 500), batch(500, 3));

        List<TaskSliceVO> rows = taskQueryService.listByProdDateRange(
                LocalDate.of(2026, 3, 1), LocalDate.of(2026, 3, 31), Arrays.asList(10, 20, 30, 40));

        verify(taskMapper, times(2)).selectList(any());
        assertEquals(503, rows.size());
        assertEquals("RW-20260301-001", rows.get(0).getTaskNo());
        assertEquals("开发中", rows.get(0).getStatusDesc(), "状态文案由后端生成，前端不映射");
    }

    @Test
    @DisplayName("TC-TM-Q04 区间切片：空结果返回空列表，不返回 null")
    void shouldReturnEmptySlice() {
        when(taskMapper.selectList(any())).thenReturn(new ArrayList<>());

        assertTrue(taskQueryService.listByProdDateRange(
                LocalDate.of(2026, 3, 1), LocalDate.of(2026, 3, 31), Arrays.asList(10)).isEmpty());
    }

    @Test
    @DisplayName("TC-TM-Q05 参与人批量：空入参与全空 ID 返回空 Map 且不查库")
    void shouldSkipMemberQueryWhenIdsBlank() {
        assertTrue(taskQueryService.mapMembersByTaskIds(null).isEmpty());
        assertTrue(taskQueryService.mapMembersByTaskIds(Collections.emptyList()).isEmpty());
        assertTrue(taskQueryService.mapMembersByTaskIds(Arrays.asList("", "  ", null)).isEmpty());

        verify(taskMemberMapper, never()).selectList(any());
    }

    @Test
    @DisplayName("TC-TM-Q06 参与人批量按 20 个任务一批：21 个 ID 共 2 次查询")
    void shouldBatchMembersByTwenty() {
        List<String> ids = new ArrayList<>();
        for (int i = 0; i < 21; i++) {
            ids.add("19" + String.format("%017d", i));
        }
        when(taskMemberMapper.selectList(any())).thenReturn(new ArrayList<>());

        taskQueryService.mapMembersByTaskIds(ids);

        verify(taskMemberMapper, times(2)).selectList(any());
    }

    @Test
    @DisplayName("TC-TM-Q07 参与人按 taskId 分组，isOwner 原样返回（均分要靠它定余数归属）")
    void shouldGroupMembersByTaskId() {
        TaskMemberEntity owner = member("T1", "P1", 1);
        TaskMemberEntity other = member("T1", "P2", 0);
        when(taskMemberMapper.selectList(any())).thenReturn(Arrays.asList(owner, other));

        Map<String, List<TaskMemberBriefVO>> map = taskQueryService.mapMembersByTaskIds(
                Collections.singletonList("T1"));

        assertEquals(1, map.size());
        List<TaskMemberBriefVO> members = map.get("T1");
        assertEquals(2, members.size());
        assertEquals("P1", members.get(0).getPersonId());
        assertEquals(1, members.get(0).getIsOwner());
        assertEquals(0, members.get(1).getIsOwner());
    }

    @Test
    @DisplayName("TC-TM-Q08 无参与人的任务不出现在 Map 中，调用方按空处理")
    void shouldOmitTaskWithoutMembers() {
        when(taskMemberMapper.selectList(any())).thenReturn(new ArrayList<>());

        Map<String, List<TaskMemberBriefVO>> map = taskQueryService.mapMembersByTaskIds(
                Collections.singletonList("T404"));

        assertNull(map.get("T404"));
        assertTrue(map.isEmpty());
    }

    @Test
    @DisplayName("TC-TM-Q09 排序：支持 prodDate 单列排序与 workload + prodDate 组合排序（不抛错）")
    void shouldAcceptProdDateAndCombinedSort() {
        Page<TaskEntity> emptyPage = new Page<>(1, 20);
        emptyPage.setRecords(new ArrayList<>());
        emptyPage.setTotal(0);
        when(taskMapper.selectPage(any(), any())).thenReturn(emptyPage);

        TaskListQueryDTO query = new TaskListQueryDTO();
        query.setSortBy("workload");
        query.setSortOrder("desc");
        query.setSecondSortBy("prodDate");
        query.setSecondSortOrder("asc");
        assertTrue(taskQueryService.list(query).getList().isEmpty());

        TaskListQueryDTO byProd = new TaskListQueryDTO();
        byProd.setSortBy("prodDate");
        byProd.setSortOrder("asc");
        assertTrue(taskQueryService.list(byProd).getList().isEmpty());
        verify(taskMapper, times(2)).selectPage(any(), any());
    }

    @Test
    @DisplayName("TC-TM-Q10 排序：第二排序字段非法 / 与主排序重复 / 方向非法均抛 1001，不查库")
    void shouldRejectInvalidSecondSort() {
        TaskListQueryDTO badField = new TaskListQueryDTO();
        badField.setSortBy("workload");
        badField.setSecondSortBy("notAColumn");
        assertEquals(ErrorCode.PARAM_INVALID.getCode(),
                assertThrows(BizException.class, () -> taskQueryService.list(badField)).getCode());

        TaskListQueryDTO duplicated = new TaskListQueryDTO();
        duplicated.setSortBy("prodDate");
        duplicated.setSecondSortBy("prodDate");
        assertEquals(ErrorCode.PARAM_INVALID.getCode(),
                assertThrows(BizException.class, () -> taskQueryService.list(duplicated)).getCode());

        TaskListQueryDTO badOrder = new TaskListQueryDTO();
        badOrder.setSortBy("workload");
        badOrder.setSecondSortBy("prodDate");
        badOrder.setSecondSortOrder("up");
        assertEquals(ErrorCode.PARAM_INVALID.getCode(),
                assertThrows(BizException.class, () -> taskQueryService.list(badOrder)).getCode());

        TaskListQueryDTO badPrimary = new TaskListQueryDTO();
        badPrimary.setSortBy("unknown");
        assertEquals(ErrorCode.PARAM_INVALID.getCode(),
                assertThrows(BizException.class, () -> taskQueryService.list(badPrimary)).getCode());
        verify(taskMapper, never()).selectPage(any(), any());
    }

    private List<TaskEntity> batch(int from, int count) {
        List<TaskEntity> rows = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            int seq = from + i + 1;
            TaskEntity entity = new TaskEntity();
            entity.setId("19" + String.format("%017d", seq));
            entity.setTaskNo("RW-20260301-" + String.format("%03d", seq));
            entity.setTaskName("任务 " + seq);
            entity.setWorkload(new BigDecimal("2.0"));
            entity.setPlanStartDate(LocalDate.of(2026, 3, 1));
            entity.setPlanEndDate(LocalDate.of(2026, 3, 31));
            entity.setStatus(20);
            rows.add(entity);
        }
        return rows;
    }

    private TaskMemberEntity member(String taskId, String personId, int isOwner) {
        TaskMemberEntity entity = new TaskMemberEntity();
        entity.setId("M-" + taskId + "-" + personId);
        entity.setTaskId(taskId);
        entity.setPersonId(personId);
        entity.setIsOwner(isOwner);
        return entity;
    }
}
