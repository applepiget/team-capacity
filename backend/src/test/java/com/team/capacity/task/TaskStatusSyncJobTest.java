package com.team.capacity.task;

import com.team.capacity.task.job.TaskStatusSyncJob;
import com.team.capacity.task.service.TaskStatusRefresher;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 任务状态跨天刷新入口单测：每日与启动均调用全量刷新，异常不向外抛。
 */
@DisplayName("M-02 任务状态跨天刷新入口")
@ExtendWith(MockitoExtension.class)
class TaskStatusSyncJobTest {

    @Mock
    private TaskStatusRefresher taskStatusRefresher;

    @Test
    @DisplayName("每日刷新与启动补偿都调用 refreshAll")
    void shouldCallRefreshAllOnBothTriggers() {
        TaskStatusSyncJob job = new TaskStatusSyncJob(taskStatusRefresher);

        job.refreshDaily();
        job.refreshOnStartup();

        verify(taskStatusRefresher, times(2)).refreshAll();
    }

    @Test
    @DisplayName("刷新抛异常时被捕获，不影响定时线程与启动")
    void shouldSwallowRefreshException() {
        when(taskStatusRefresher.refreshAll()).thenThrow(new RuntimeException("db down"));
        TaskStatusSyncJob job = new TaskStatusSyncJob(taskStatusRefresher);

        job.refreshDaily();
        job.refreshOnStartup();

        verify(taskStatusRefresher, times(2)).refreshAll();
    }
}
