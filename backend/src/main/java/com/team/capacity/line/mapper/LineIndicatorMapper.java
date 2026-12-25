package com.team.capacity.line.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.team.capacity.line.entity.LineIndicatorEntity;
import org.apache.ibatis.annotations.Mapper;

/**
 * 条线绩效指标数据访问：单表 CRUD。
 */
@Mapper
public interface LineIndicatorMapper extends BaseMapper<LineIndicatorEntity> {
}
