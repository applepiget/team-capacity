package com.team.capacity.task.job;

import com.team.capacity.task.service.TaskStatusRefresher;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 任务状态跨天刷新入口：每日零点推动日期已到的任务进入新阶段，应用启动时补偿停机期间跨过的零点。
 *
 * <p>两次都调用同一个全量刷新方法，不含第二套规则；刷新本身幂等、条件更新，重复执行无副作用。</p>
 */
@Slf4j
@Component
public class TaskStatusSyncJob {

    private final TaskStatusRefresher taskStatusRefresher;

    public TaskStatusSyncJob(TaskStatusRefresher taskStatusRefresher) {
        this.taskStatusRefresher = taskStatusRefresher;
    }

    /**
     * 每日零点刷新（东八区）。
     */
    @Scheduled(cron = "0 0 0 * * ?", zone = "Asia/Shanghai")
    public void refreshDaily() {
        try {
            taskStatusRefresher.refreshAll();
        } catch (RuntimeException e) {
            log.error("每日任务状态刷新失败", e);
        }
    }

    /**
     * 应用启动完成后补偿一次：覆盖停机期间跨过的零点，并纠正存量不一致状态。
     */
    @EventListener(ApplicationReadyEvent.class)
    public void refreshOnStartup() {
        try {
            taskStatusRefresher.refreshAll();
        } catch (RuntimeException e) {
            log.error("启动任务状态刷新失败", e);
        }
    }
}
