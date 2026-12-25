package com.team.capacity.auth.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.team.capacity.auth.entity.UserRoleEntity;
import org.apache.ibatis.annotations.Mapper;

/**
 * 账号角色关联数据访问：仅单表 CRUD，禁止 JOIN。
 */
@Mapper
public interface UserRoleMapper extends BaseMapper<UserRoleEntity> {
}
