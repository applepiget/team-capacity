package com.team.capacity.line.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.team.capacity.line.entity.LineEntity;
import org.apache.ibatis.annotations.Mapper;

/**
 * 条线（评价维度）数据访问：单表 CRUD。
 */
@Mapper
public interface LineMapper extends BaseMapper<LineEntity> {
}
