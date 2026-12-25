package com.team.capacity.auth.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.team.capacity.auth.context.AuthUser;
import com.team.capacity.auth.entity.RoleEntity;
import com.team.capacity.auth.entity.RolePermissionEntity;
import com.team.capacity.auth.entity.UserAccountEntity;
import com.team.capacity.auth.entity.UserRoleEntity;
import com.team.capacity.auth.enums.DataScopeEnum;
import com.team.capacity.auth.enums.PermissionEnum;
import com.team.capacity.auth.enums.RoleEnum;
import com.team.capacity.auth.mapper.RoleMapper;
import com.team.capacity.auth.mapper.RolePermissionMapper;
import com.team.capacity.auth.mapper.UserRoleMapper;
import com.team.capacity.auth.vo.RoleBriefVO;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 登录权限快照加载器：按账号查启用角色、权限点并集与数据范围，供登录与每次请求鉴权复用。
 *
 * <p>全部为单表查询，应用层组装（遵守「禁止 JOIN」红线）。
 * 账号绑定内置 {@code manager} 角色时直接视为全部可配置权限点，不查角色权限表；
 * 否则权限点取各启用角色权限并集；数据范围取各角色最宽（任一 ALL 即 ALL）。</p>
 */
@Component
public class AuthSnapshotLoader {

    private final UserRoleMapper userRoleMapper;

    private final RoleMapper roleMapper;

    private final RolePermissionMapper rolePermissionMapper;

    public AuthSnapshotLoader(UserRoleMapper userRoleMapper, RoleMapper roleMapper,
                              RolePermissionMapper rolePermissionMapper) {
        this.userRoleMapper = userRoleMapper;
        this.roleMapper = roleMapper;
        this.rolePermissionMapper = rolePermissionMapper;
    }

    /**
     * 构建当前账号的登录身份（含启用角色、权限点并集、数据范围）。
     *
     * @param account    账号
     * @param personName 绑定人员姓名（可空）
     * @return 登录身份；账号无启用角色时 roles 为空集合，由调用方决定是否拒绝
     */
    public AuthUser buildAuthUser(UserAccountEntity account, String personName) {
        List<RoleEntity> roles = loadEnabledRoles(account.getId());

        AuthUser user = new AuthUser();
        user.setUserId(account.getId());
        user.setUsername(account.getUsername());
        user.setPersonId(account.getPersonId());
        user.setPersonName(personName);
        user.setMustChangePwd(Integer.valueOf(1).equals(account.getMustChangePwd()));

        List<RoleBriefVO> briefs = new ArrayList<>(roles.size());
        for (RoleEntity role : roles) {
            briefs.add(new RoleBriefVO(role.getId(), role.getRoleCode(), role.getRoleName()));
        }
        user.setRoles(briefs);

        boolean manager = false;
        boolean fullScope = false;
        for (RoleEntity role : roles) {
            if (RoleEnum.MANAGER.getCode().equals(role.getRoleCode())) {
                manager = true;
            }
            if (DataScopeEnum.ALL.getCode().equals(role.getDataScope())) {
                fullScope = true;
            }
        }
        user.setPermissions(loadPermissions(roles, manager));
        user.setDataScope(fullScope ? DataScopeEnum.ALL : DataScopeEnum.OWN);
        return user;
    }

    /**
     * 加载账号的启用角色（按 sortNo、id 升序）。
     *
     * @param userId 账号 ID
     * @return 启用角色列表；无则空集合
     */
    public List<RoleEntity> loadEnabledRoles(String userId) {
        List<UserRoleEntity> links = userRoleMapper.selectList(Wrappers.<UserRoleEntity>lambdaQuery()
                .eq(UserRoleEntity::getUserId, userId));
        if (links.isEmpty()) {
            return Collections.emptyList();
        }
        Set<String> roleIds = new LinkedHashSet<>();
        for (UserRoleEntity link : links) {
            roleIds.add(link.getRoleId());
        }
        return roleMapper.selectList(Wrappers.<RoleEntity>lambdaQuery()
                .in(RoleEntity::getId, roleIds)
                .eq(RoleEntity::getStatus, 1)
                .orderByAsc(RoleEntity::getSortNo)
                .orderByAsc(RoleEntity::getId));
    }

    /**
     * 计算权限点并集（按权限树顺序输出）。
     *
     * @param roles   启用角色
     * @param manager 是否含内置 manager 角色
     * @return 权限点集合
     */
    private Set<String> loadPermissions(List<RoleEntity> roles, boolean manager) {
        if (manager) {
            return new LinkedHashSet<>(PermissionEnum.configurableCodes());
        }
        Set<String> granted = new LinkedHashSet<>();
        if (!roles.isEmpty()) {
            Set<String> roleIds = new LinkedHashSet<>();
            for (RoleEntity role : roles) {
                roleIds.add(role.getId());
            }
            List<RolePermissionEntity> rows = rolePermissionMapper.selectList(Wrappers.<RolePermissionEntity>lambdaQuery()
                    .in(RolePermissionEntity::getRoleId, roleIds));
            for (RolePermissionEntity row : rows) {
                granted.add(row.getPermCode());
            }
        }
        Set<String> ordered = new LinkedHashSet<>();
        for (String code : PermissionEnum.configurableCodes()) {
            if (granted.contains(code)) {
                ordered.add(code);
            }
        }
        return ordered;
    }
}
