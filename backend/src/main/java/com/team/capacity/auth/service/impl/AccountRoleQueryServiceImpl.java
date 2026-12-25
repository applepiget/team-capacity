package com.team.capacity.auth.service.impl;

import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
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
import com.team.capacity.auth.service.AccountRoleQueryService;
import com.team.capacity.person.service.PersonQueryService;
import com.team.capacity.person.vo.PersonBriefVO;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 账号角色与权限查询实现：单表查询 + 应用层聚合。
 */
@Service
public class AccountRoleQueryServiceImpl implements AccountRoleQueryService {

    private final UserAccountMapper userAccountMapper;

    private final UserRoleMapper userRoleMapper;

    private final RoleMapper roleMapper;

    private final RolePermissionMapper rolePermissionMapper;

    private final PersonQueryService personQueryService;

    public AccountRoleQueryServiceImpl(UserAccountMapper userAccountMapper, UserRoleMapper userRoleMapper,
                                       RoleMapper roleMapper, RolePermissionMapper rolePermissionMapper,
                                       PersonQueryService personQueryService) {
        this.userAccountMapper = userAccountMapper;
        this.userRoleMapper = userRoleMapper;
        this.roleMapper = roleMapper;
        this.rolePermissionMapper = rolePermissionMapper;
        this.personQueryService = personQueryService;
    }

    @Override
    public boolean hasRole(String personId, String roleCode) {
        if (StrUtil.isBlank(roleCode)) {
            return false;
        }
        for (RoleEntity role : enabledRolesOf(personId)) {
            if (roleCode.equals(role.getRoleCode())) {
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean isTeamLeader(String personId) {
        return hasRole(personId, RoleEnum.TEAM_LEADER.getCode());
    }

    @Override
    public boolean hasPermission(String personId, String permissionCode) {
        if (StrUtil.isBlank(permissionCode)) {
            return false;
        }
        List<RoleEntity> roles = enabledRolesOf(personId);
        if (roles.isEmpty()) {
            return false;
        }
        for (RoleEntity role : roles) {
            if (RoleEnum.MANAGER.getCode().equals(role.getRoleCode())) {
                return PermissionEnum.isConfigurable(permissionCode);
            }
        }
        Set<String> roleIds = new LinkedHashSet<>();
        for (RoleEntity role : roles) {
            roleIds.add(role.getId());
        }
        List<RolePermissionEntity> rows = rolePermissionMapper.selectList(Wrappers.<RolePermissionEntity>lambdaQuery()
                .in(RolePermissionEntity::getRoleId, roleIds));
        for (RolePermissionEntity row : rows) {
            if (permissionCode.equals(row.getPermCode()) && PermissionEnum.isConfigurable(permissionCode)) {
                return true;
            }
        }
        return false;
    }

    @Override
    public List<String> listPersonIdsByRole(String roleCode) {
        if (StrUtil.isBlank(roleCode)) {
            return Collections.emptyList();
        }
        List<RoleEntity> roles = roleMapper.selectList(Wrappers.<RoleEntity>lambdaQuery()
                .eq(RoleEntity::getRoleCode, roleCode)
                .eq(RoleEntity::getStatus, 1));
        if (roles.isEmpty()) {
            return Collections.emptyList();
        }
        Set<String> roleIds = new LinkedHashSet<>();
        for (RoleEntity role : roles) {
            roleIds.add(role.getId());
        }
        List<UserRoleEntity> links = userRoleMapper.selectList(Wrappers.<UserRoleEntity>lambdaQuery()
                .in(UserRoleEntity::getRoleId, roleIds));
        if (links.isEmpty()) {
            return Collections.emptyList();
        }
        Set<String> userIds = new LinkedHashSet<>();
        for (UserRoleEntity link : links) {
            userIds.add(link.getUserId());
        }
        List<UserAccountEntity> accounts = userAccountMapper.selectList(Wrappers.<UserAccountEntity>lambdaQuery()
                .in(UserAccountEntity::getId, userIds)
                .eq(UserAccountEntity::getStatus, 1));
        Set<String> personIds = new LinkedHashSet<>();
        for (UserAccountEntity account : accounts) {
            if (StrUtil.isNotBlank(account.getPersonId())) {
                personIds.add(account.getPersonId());
            }
        }
        if (personIds.isEmpty()) {
            return Collections.emptyList();
        }
        Map<String, PersonBriefVO> persons = personQueryService.mapByIds(personIds);
        List<String> result = new ArrayList<>();
        for (String personId : personIds) {
            PersonBriefVO person = persons.get(personId);
            if (person != null && Integer.valueOf(1).equals(person.getStatus())) {
                result.add(personId);
            }
        }
        return result;
    }

    @Override
    public Set<String> roleCodesOfPerson(String personId) {
        Set<String> codes = new LinkedHashSet<>();
        for (RoleEntity role : enabledRolesOf(personId)) {
            codes.add(role.getRoleCode());
        }
        return codes;
    }

    /**
     * 人员绑定启用账号的启用角色。
     *
     * @param personId 人员 ID
     * @return 启用角色列表；无则空集合
     */
    private List<RoleEntity> enabledRolesOf(String personId) {
        if (StrUtil.isBlank(personId)) {
            return Collections.emptyList();
        }
        List<UserAccountEntity> accounts = userAccountMapper.selectList(Wrappers.<UserAccountEntity>lambdaQuery()
                .eq(UserAccountEntity::getPersonId, personId)
                .eq(UserAccountEntity::getStatus, 1));
        if (accounts.isEmpty()) {
            return Collections.emptyList();
        }
        String userId = accounts.get(0).getId();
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
                .eq(RoleEntity::getStatus, 1));
    }
}
