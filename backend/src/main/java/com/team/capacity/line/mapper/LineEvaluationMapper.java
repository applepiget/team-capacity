package com.team.capacity.line.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.team.capacity.line.entity.LineEvaluationEntity;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 条线主观评价数据访问：单表 CRUD + 年度列表。
 */
@Mapper
public interface LineEvaluationMapper extends BaseMapper<LineEvaluationEntity> {

    /**
     * 有评价记录的年度列表（升序）。
     *
     * @return 年度列表
     */
    @Select("SELECT DISTINCT stat_year FROM team_line_evaluation ORDER BY stat_year")
    List<Integer> selectYears();
}
