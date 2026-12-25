package com.team.capacity.auth.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.team.capacity.auth.entity.RoleEntity;
import org.apache.ibatis.annotations.Mapper;

/**
 * 角色数据访问：仅单表 CRUD，禁止 JOIN。
 */
@Mapper
public interface RoleMapper extends BaseMapper<RoleEntity> {
}
