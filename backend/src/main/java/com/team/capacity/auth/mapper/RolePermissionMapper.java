package com.team.capacity.auth.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.team.capacity.auth.entity.RolePermissionEntity;
import org.apache.ibatis.annotations.Mapper;

/**
 * 角色权限点数据访问：仅单表 CRUD，禁止 JOIN。
 */
@Mapper
public interface RolePermissionMapper extends BaseMapper<RolePermissionEntity> {
}
