package com.team.capacity.task.service.impl;

import cn.hutool.core.collection.CollUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.team.capacity.task.domain.TaskStatusResolver;
import com.team.capacity.task.entity.TaskEntity;
import com.team.capacity.task.enums.TaskStatusEnum;
import com.team.capacity.task.mapper.TaskMapper;
import com.team.capacity.task.service.TaskStatusRefresher;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;

/**
 * 任务状态刷新实现：读日期算状态，只回写与当前不一致的非人工状态行。
 *
 * <p>回写用 {@code WHERE id=? AND status=旧值} 条件更新，不碰 {@code version}、
 * {@code updated_at}、{@code updated_by}：自动推进不是人工编辑，不应触发乐观锁冲突或列表重排。</p>
 */
@Slf4j
@Service
public class TaskStatusRefresherImpl implements TaskStatusRefresher {

    /** 全量刷新每页条数，远小于单次查询 1000 行上限 */
    private static final int PAGE_SIZE = 200;

    private static final String LIMIT_PREFIX = "LIMIT ";

    /**
     * 自动计算覆盖的状态：待开始 / 开发中 / 功能测试中 / 已交付正式版 / 投产完成。
     *
     * <p>包含投产完成是因为边界规则为「里程碑当天保持上一阶段」：投产当天应仍是
     * 已交付正式版，若历史数据已是 50（旧规则或日期被回改），全量刷新需要能把它纠正回 40。</p>
     */
    private static final List<Integer> AUTO_STATUSES = Arrays.asList(
            TaskStatusEnum.PENDING.getCode(), TaskStatusEnum.DEVELOPING.getCode(),
            TaskStatusEnum.TESTING.getCode(), TaskStatusEnum.DELIVERED.getCode(),
            TaskStatusEnum.LIVE.getCode());

    private final TaskMapper taskMapper;

    public TaskStatusRefresherImpl(TaskMapper taskMapper) {
        this.taskMapper = taskMapper;
    }

    @Override
    public int refresh(Collection<String> taskIds) {
        if (CollUtil.isEmpty(taskIds)) {
            return 0;
        }
        List<TaskEntity> tasks = taskMapper.selectList(Wrappers.<TaskEntity>lambdaQuery()
                .select(TaskEntity::getId, TaskEntity::getStatus, TaskEntity::getPlanStartDate,
                        TaskEntity::getFtDate, TaskEntity::getReleaseDate, TaskEntity::getProdDate)
                .in(TaskEntity::getId, taskIds));
        return refreshTasks(tasks, TaskStatusResolver.today());
    }

    @Override
    public int refreshAll() {
        LocalDate today = TaskStatusResolver.today();
        int scanned = 0;
        int updated = 0;
        String lastId = null;
        while (true) {
            LambdaQueryWrapper<TaskEntity> wrapper = Wrappers.<TaskEntity>lambdaQuery()
                    .select(TaskEntity::getId, TaskEntity::getStatus, TaskEntity::getPlanStartDate,
                            TaskEntity::getFtDate, TaskEntity::getReleaseDate, TaskEntity::getProdDate)
                    .in(TaskEntity::getStatus, AUTO_STATUSES)
                    .orderByAsc(TaskEntity::getId)
                    .last(LIMIT_PREFIX + PAGE_SIZE);
            if (lastId != null) {
                // 主键游标翻页：不用 offset，避免深翻页退化
                wrapper.gt(TaskEntity::getId, lastId);
            }
            List<TaskEntity> rows = taskMapper.selectList(wrapper);
            if (rows.isEmpty()) {
                break;
            }
            updated += refreshTasks(rows, today);
            scanned += rows.size();
            if (rows.size() < PAGE_SIZE) {
                break;
            }
            lastId = rows.get(rows.size() - 1).getId();
        }
        log.info("任务状态刷新完成：日期={}，扫描={}，更新={}", today, scanned, updated);
        return updated;
    }

    /**
     * 逐条重算并条件回写。
     *
     * @param tasks 待刷新任务（至少含 id、status、四个日期）
     * @param today 业务日期
     * @return 实际更新行数
     */
    private int refreshTasks(List<TaskEntity> tasks, LocalDate today) {
        int updated = 0;
        for (TaskEntity task : tasks) {
            if (TaskStatusResolver.isManual(task.getStatus())) {
                continue;
            }
            Integer desired = TaskStatusResolver.resolve(today, task.getPlanStartDate(), task.getFtDate(),
                    task.getReleaseDate(), task.getProdDate());
            if (desired.equals(task.getStatus())) {
                continue;
            }
            LambdaUpdateWrapper<TaskEntity> update = Wrappers.lambdaUpdate();
            update.eq(TaskEntity::getId, task.getId())
                    .eq(TaskEntity::getStatus, task.getStatus())
                    .set(TaskEntity::getStatus, desired);
            updated += taskMapper.update(null, update);
        }
        return updated;
    }
}
