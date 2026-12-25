package com.team.capacity.person.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.team.capacity.person.entity.PersonEntity;
import org.apache.ibatis.annotations.Mapper;

/**
 * 人员表数据访问：仅单表 CRUD，禁止自定义 JOIN SQL。
 */
@Mapper
public interface PersonMapper extends BaseMapper<PersonEntity> {
}
