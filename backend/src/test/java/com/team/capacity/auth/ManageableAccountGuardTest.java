package com.team.capacity.auth;

import com.team.capacity.auth.constant.PermissionCodes;
import com.team.capacity.auth.entity.RoleEntity;
import com.team.capacity.auth.entity.RolePermissionEntity;
import com.team.capacity.auth.entity.UserAccountEntity;
import com.team.capacity.auth.entity.UserRoleEntity;
import com.team.capacity.auth.mapper.RoleMapper;
import com.team.capacity.auth.mapper.RolePermissionMapper;
import com.team.capacity.auth.mapper.UserAccountMapper;
import com.team.capacity.auth.mapper.UserRoleMapper;
import com.team.capacity.auth.service.ManageableAccountGuard;
import com.team.capacity.common.exception.BizException;
import com.team.capacity.common.exception.ErrorCode;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Arrays;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

/**
 * 管理能力保护单测：变更后必须仍有启用账号同时拥有 account:manage 与 role:manage（manager 视为全权）。
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("M-05 管理账号保护（R-R-6）")
class ManageableAccountGuardTest {

    @Mock
    private UserAccountMapper userAccountMapper;

    @Mock
    private UserRoleMapper userRoleMapper;

    @Mock
    private RoleMapper roleMapper;

    @Mock
    private RolePermissionMapper rolePermissionMapper;

    private ManageableAccountGuard guard;

    @BeforeAll
    static void initEntityCaches() {
        AuthTestSupport.initEntityCaches();
    }

    @BeforeEach
    void setUp() {
        guard = new ManageableAccountGuard(userAccountMapper, userRoleMapper, roleMapper, rolePermissionMapper);
    }

    private UserAccountEntity account(String id) {
        UserAccountEntity account = new UserAccountEntity();
        account.setId(id);
        account.setStatus(1);
        return account;
    }

    private UserRoleEntity link(String userId, String roleId) {
        UserRoleEntity link = new UserRoleEntity();
        link.setUserId(userId);
        link.setRoleId(roleId);
        return link;
    }

    private RoleEntity role(String id, String code) {
        RoleEntity role = new RoleEntity();
        role.setId(id);
        role.setRoleCode(code);
        role.setStatus(1);
        return role;
    }

    private RolePermissionEntity perm(String roleId, String code) {
        RolePermissionEntity row = new RolePermissionEntity();
        row.setRoleId(roleId);
        row.setPermCode(code);
        return row;
    }

    @Test
    @DisplayName("无启用账号时拒绝")
    void shouldRejectWhenNoEnabledAccount() {
        when(userAccountMapper.selectList(any())).thenReturn(Collections.emptyList());

        BizException ex = assertThrows(BizException.class, () -> guard.assertManageableExists());
        assertEquals(ErrorCode.PARAM_INVALID.getCode(), ex.getCode());
    }

    @Test
    @DisplayName("启用账号绑定内置 manager 角色即满足（全权）")
    void shouldPassWithManagerAccount() {
        when(userAccountMapper.selectList(any())).thenReturn(Collections.singletonList(account("u1")));
        when(userRoleMapper.selectList(any())).thenReturn(Collections.singletonList(link("u1", "role_manager")));
        when(roleMapper.selectList(any())).thenReturn(Collections.singletonList(role("role_manager", "manager")));

        assertDoesNotThrow(() -> guard.assertManageableExists());
    }

    @Test
    @DisplayName("非 manager 角色同时含 account:manage 与 role:manage 时满足")
    void shouldPassWithBothPermissions() {
        when(userAccountMapper.selectList(any())).thenReturn(Collections.singletonList(account("u1")));
        when(userRoleMapper.selectList(any())).thenReturn(Collections.singletonList(link("u1", "r1")));
        when(roleMapper.selectList(any())).thenReturn(Collections.singletonList(role("r1", "custom_admin")));
        when(rolePermissionMapper.selectList(any())).thenReturn(Arrays.asList(
                perm("r1", PermissionCodes.ACCOUNT_MANAGE), perm("r1", PermissionCodes.ROLE_MANAGE)));

        assertDoesNotThrow(() -> guard.assertManageableExists());
    }

    @Test
    @DisplayName("仅含其中一个权限时拒绝")
    void shouldRejectWithOnlyOnePermission() {
        when(userAccountMapper.selectList(any())).thenReturn(Collections.singletonList(account("u1")));
        when(userRoleMapper.selectList(any())).thenReturn(Collections.singletonList(link("u1", "r1")));
        when(roleMapper.selectList(any())).thenReturn(Collections.singletonList(role("r1", "custom_admin")));
        when(rolePermissionMapper.selectList(any())).thenReturn(Collections.singletonList(
                perm("r1", PermissionCodes.ACCOUNT_MANAGE)));

        assertThrows(BizException.class, () -> guard.assertManageableExists());
    }
}
