package com.team.capacity.config.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.team.capacity.config.entity.CalendarDayEntity;
import org.apache.ibatis.annotations.Mapper;

/**
 * 日历例外日数据访问：单表 CRUD，区间扫描走 uk_cal_date，无 JOIN、无函数。
 */
@Mapper
public interface CalendarDayMapper extends BaseMapper<CalendarDayEntity> {
}
