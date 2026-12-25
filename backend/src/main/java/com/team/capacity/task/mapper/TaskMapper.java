package com.team.capacity.task.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.team.capacity.task.entity.TaskEntity;
import org.apache.ibatis.annotations.Mapper;

/**
 * 任务主表数据访问：仅单表 CRUD，禁止自定义 JOIN SQL。
 */
@Mapper
public interface TaskMapper extends BaseMapper<TaskEntity> {
}
