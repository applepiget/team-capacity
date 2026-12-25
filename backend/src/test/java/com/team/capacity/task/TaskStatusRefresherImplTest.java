package com.team.capacity.task;

import com.team.capacity.task.domain.TaskStatusResolver;
import com.team.capacity.task.entity.TaskEntity;
import com.team.capacity.task.mapper.TaskMapper;
import com.team.capacity.task.service.impl.TaskStatusRefresherImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 任务状态刷新单测：只改写不一致的非人工状态行；人工状态与已正确行不更新；空入参不查库。
 */
@DisplayName("M-02 任务状态刷新")
@ExtendWith(MockitoExtension.class)
class TaskStatusRefresherImplTest extends TaskTestSupport {

    @Mock
    private TaskMapper taskMapper;

    private TaskStatusRefresherImpl refresher;

    /** 以当天日期构造任务样本，避免依赖系统时间 */
    private final LocalDate today = TaskStatusResolver.today();

    @BeforeEach
    void setUp() {
        refresher = new TaskStatusRefresherImpl(taskMapper);
    }

    private TaskEntity task(String id, Integer status, LocalDate prodDate) {
        TaskEntity entity = new TaskEntity();
        entity.setId(id);
        entity.setStatus(status);
        entity.setPlanStartDate(prodDate == null ? null : prodDate.minusDays(10));
        entity.setFtDate(prodDate == null ? null : prodDate.minusDays(5));
        entity.setReleaseDate(prodDate == null ? null : prodDate.minusDays(2));
        entity.setProdDate(prodDate);
        return entity;
    }

    @Test
    @DisplayName("refresh：已过投产日但仍是待开始 → 条件更新为 50；人工状态与已正确行跳过")
    void shouldUpdateOnlyMismatchedAutoStatus() {
        when(taskMapper.selectList(any())).thenReturn(Arrays.asList(
                task("t1", 10, today.minusDays(1)),   // 已过投产日，应为 50 → 更新
                task("t2", 70, today),                // 人工暂停 → 跳过
                task("t3", 50, today.minusDays(1)),   // 已正确 → 跳过
                task("t4", 60, today)));              // 人工关闭 → 跳过
        when(taskMapper.update(isNull(), any())).thenReturn(1);

        int updated = refresher.refresh(Arrays.asList("t1", "t2", "t3", "t4"));

        assertEquals(1, updated);
        verify(taskMapper, times(1)).update(isNull(), any());
    }

    @Test
    @DisplayName("refresh：空入参 → 返回 0，不查库不更新")
    void shouldIgnoreEmptyIds() {
        assertEquals(0, refresher.refresh(Collections.emptyList()));
        verify(taskMapper, never()).selectList(any());
        verify(taskMapper, never()).update(any(), any());
    }

    @Test
    @DisplayName("refresh：条件更新未命中（并发改状态）→ 实际更新数 0，不报错")
    void shouldCountAffectedRows() {
        when(taskMapper.selectList(any())).thenReturn(Collections.singletonList(task("t1", 10, today)));
        when(taskMapper.update(isNull(), any())).thenReturn(0);

        assertEquals(0, refresher.refresh(Collections.singletonList("t1")));
    }

    @Test
    @DisplayName("refresh：投产日恰为今天但已是 50（旧规则数据）→ 纠回 40；投产日已过保持 50")
    void shouldDowngradeLiveOnBoundaryDay() {
        when(taskMapper.selectList(any())).thenReturn(Arrays.asList(
                task("t1", 50, today),                  // 投产当天不应是投产完成 → 纠回 40
                task("t2", 50, today.minusDays(1))));   // 已过投产日，保持 50
        when(taskMapper.update(isNull(), any())).thenReturn(1);

        int updated = refresher.refresh(Arrays.asList("t1", "t2"));

        assertEquals(1, updated);
        verify(taskMapper, times(1)).update(isNull(), any());
    }

    @Test
    @DisplayName("refreshAll：单页扫描并按日期更新；全部正确时第二次执行更新数为 0")
    void shouldRefreshAllAndBeIdempotent() {
        when(taskMapper.selectList(any()))
                .thenReturn(Collections.singletonList(task("t1", 10, today)))
                .thenReturn(Collections.emptyList());
        when(taskMapper.update(isNull(), any())).thenReturn(1);

        assertEquals(1, refresher.refreshAll());

        // 第二次扫描已是 50（不在 10~40 候选）→ 无更新
        when(taskMapper.selectList(any())).thenReturn(Collections.emptyList());
        assertEquals(0, refresher.refreshAll());
    }
}
