package com.team.capacity.task.service;

import java.util.Collection;

/**
 * 任务状态刷新：按日期重算 {@code 10~50} 的状态并回写，是自动状态的唯一写入口。
 *
 * <p>写入路径（新建 / 批量新建 / 导入 / 编辑）落库后调用 {@link #refresh(Collection)}；
 * 跨天由 {@link #refreshAll()} 兜底。{@code 60/70/80} 为人工干预状态，刷新时跳过。</p>
 */
public interface TaskStatusRefresher {

    /**
     * 刷新指定任务的状态（单个或批量共用）。
     *
     * @param taskIds 任务主键集合，空集合直接返回 0
     * @return 实际更新行数
     */
    int refresh(Collection<String> taskIds);

    /**
     * 全量刷新：按时钟推进，只扫描 {@code 10~50} 的任务（人工状态 60/70/80 不进入扫描）。
     *
     * @return 实际更新行数
     */
    int refreshAll();
}
