package com.team.capacity.line.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.team.capacity.line.entity.LineEvalRankEntity;
import org.apache.ibatis.annotations.Mapper;

/**
 * 主观评价成员排名数据访问：单表 CRUD。
 */
@Mapper
public interface LineEvalRankMapper extends BaseMapper<LineEvalRankEntity> {
}
