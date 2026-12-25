package com.team.capacity.line.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.team.capacity.line.entity.LineSettingEntity;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 条线年度评分配置数据访问：单表 CRUD + 年度列表。
 */
@Mapper
public interface LineSettingMapper extends BaseMapper<LineSettingEntity> {

    /**
     * 已有配置的年度列表（升序）。
     *
     * @return 年度列表
     */
    @Select("SELECT DISTINCT stat_year FROM team_line_setting ORDER BY stat_year")
    List<Integer> selectYears();
}
