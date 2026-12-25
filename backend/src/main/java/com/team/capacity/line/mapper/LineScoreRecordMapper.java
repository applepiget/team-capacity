package com.team.capacity.line.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.team.capacity.line.entity.LineScoreRecordEntity;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 条线加减分记录数据访问：单表 CRUD + 年度列表。
 */
@Mapper
public interface LineScoreRecordMapper extends BaseMapper<LineScoreRecordEntity> {

    /**
     * 有加减分记录的年度列表（升序）。
     *
     * @return 年度列表
     */
    @Select("SELECT DISTINCT stat_year FROM team_line_score_record ORDER BY stat_year")
    List<Integer> selectYears();
}
