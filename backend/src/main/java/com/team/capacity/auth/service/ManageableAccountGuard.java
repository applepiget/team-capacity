package com.team.capacity.auth.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.team.capacity.auth.constant.PermissionCodes;
import com.team.capacity.auth.entity.RoleEntity;
import com.team.capacity.auth.entity.RolePermissionEntity;
import com.team.capacity.auth.entity.UserAccountEntity;
import com.team.capacity.auth.entity.UserRoleEntity;
import com.team.capacity.auth.enums.PermissionEnum;
import com.team.capacity.auth.enums.RoleEnum;
import com.team.capacity.auth.mapper.RoleMapper;
import com.team.capacity.auth.mapper.RolePermissionMapper;
import com.team.capacity.auth.mapper.UserAccountMapper;
import com.team.capacity.auth.mapper.UserRoleMapper;
import com.team.capacity.common.exception.BizException;
import com.team.capacity.common.exception.ErrorCode;
import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 管理能力保护（R-R-6）：任何削弱管理能力的变更完成后，系统必须仍存在至少一个
 * 「启用账号且其启用角色同时拥有 {@code account:manage} 与 {@code role:manage}」。
 *
 * <p>在写操作事务内、变更之后调用；不满足抛 1001 由事务回滚。全部单表查询、应用层聚合。</p>
 */
@Component
public class ManageableAccountGuard {

    private final UserAccountMapper userAccountMapper;

    private final UserRoleMapper userRoleMapper;

    private final RoleMapper roleMapper;

    private final RolePermissionMapper rolePermissionMapper;

    public ManageableAccountGuard(UserAccountMapper userAccountMapper, UserRoleMapper userRoleMapper,
                                  RoleMapper roleMapper, RolePermissionMapper rolePermissionMapper) {
        this.userAccountMapper = userAccountMapper;
        this.userRoleMapper = userRoleMapper;
        this.roleMapper = roleMapper;
        this.rolePermissionMapper = rolePermissionMapper;
    }

    /**
     * 校验变更后仍存在可管理账号与角色的启用账号。
     *
     * @throws BizException 1001 表示不再存在可管理账号
     */
    public void assertManageableExists() {
        List<UserAccountEntity> accounts = userAccountMapper.selectList(Wrappers.<UserAccountEntity>lambdaQuery()
                .eq(UserAccountEntity::getStatus, 1));
        if (accounts.isEmpty()) {
            throw reject();
        }
        Set<String> accountIds = new LinkedHashSet<>();
        for (UserAccountEntity account : accounts) {
            accountIds.add(account.getId());
        }
        List<UserRoleEntity> links = userRoleMapper.selectList(Wrappers.<UserRoleEntity>lambdaQuery()
                .in(UserRoleEntity::getUserId, accountIds));
        if (links.isEmpty()) {
            throw reject();
        }
        Set<String> roleIds = new LinkedHashSet<>();
        for (UserRoleEntity link : links) {
            roleIds.add(link.getRoleId());
        }
        List<RoleEntity> roles = roleMapper.selectList(Wrappers.<RoleEntity>lambdaQuery()
                .in(RoleEntity::getId, roleIds)
                .eq(RoleEntity::getStatus, 1));
        if (roles.isEmpty()) {
            throw reject();
        }
        Map<String, RoleEntity> roleMap = new LinkedHashMap<>();
        Set<String> managerRoleIds = new HashSet<>();
        for (RoleEntity role : roles) {
            roleMap.put(role.getId(), role);
            if (RoleEnum.MANAGER.getCode().equals(role.getRoleCode())) {
                managerRoleIds.add(role.getId());
            }
        }
        // 绑定内置 manager 角色（全权）的启用账号直接满足
        for (UserRoleEntity link : links) {
            if (managerRoleIds.contains(link.getRoleId())) {
                return;
            }
        }
        // 其余角色按权限点并集判定
        List<RolePermissionEntity> permRows = rolePermissionMapper.selectList(Wrappers.<RolePermissionEntity>lambdaQuery()
                .in(RolePermissionEntity::getRoleId, roleMap.keySet()));
        Map<String, Set<String>> rolePerms = new HashMap<>();
        for (RolePermissionEntity row : permRows) {
            if (!PermissionEnum.isConfigurable(row.getPermCode())) {
                continue;
            }
            rolePerms.computeIfAbsent(row.getRoleId(), k -> new HashSet<>()).add(row.getPermCode());
        }
        Map<String, Set<String>> accountPerms = new HashMap<>();
        for (UserRoleEntity link : links) {
            if (!roleMap.containsKey(link.getRoleId())) {
                continue;
            }
            Set<String> merged = accountPerms.computeIfAbsent(link.getUserId(), k -> new HashSet<>());
            Set<String> granted = rolePerms.get(link.getRoleId());
            if (granted != null) {
                merged.addAll(granted);
            }
        }
        for (Set<String> perms : accountPerms.values()) {
            if (perms.contains(PermissionCodes.ACCOUNT_MANAGE) && perms.contains(PermissionCodes.ROLE_MANAGE)) {
                return;
            }
        }
        throw reject();
    }

    private BizException reject() {
        return new BizException(ErrorCode.PARAM_INVALID,
                "至少保留一个同时拥有账号管理与角色权限管理权限的启用账号");
    }
}
