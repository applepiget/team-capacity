package com.team.capacity.task.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.team.capacity.task.entity.TaskItemEntity;
import org.apache.ibatis.annotations.Mapper;

/**
 * 任务需求项数据访问：仅单表 CRUD，禁止自定义 JOIN SQL。
 */
@Mapper
public interface TaskItemMapper extends BaseMapper<TaskItemEntity> {
}
