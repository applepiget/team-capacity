package com.team.capacity.auth;

import com.team.capacity.auth.dto.RoleSaveDTO;
import com.team.capacity.auth.dto.RoleStatusDTO;
import com.team.capacity.auth.entity.RoleEntity;
import com.team.capacity.auth.entity.RolePermissionEntity;
import com.team.capacity.auth.entity.UserRoleEntity;
import com.team.capacity.auth.enums.PermissionEnum;
import com.team.capacity.auth.mapper.RoleMapper;
import com.team.capacity.auth.mapper.RolePermissionMapper;
import com.team.capacity.auth.mapper.UserRoleMapper;
import com.team.capacity.auth.service.ManageableAccountGuard;
import com.team.capacity.auth.service.impl.RoleServiceImpl;
import com.team.capacity.auth.vo.PermissionGroupVO;
import com.team.capacity.auth.vo.RoleDetailVO;
import com.team.capacity.auth.vo.RoleVO;
import com.team.capacity.common.exception.BizException;
import com.team.capacity.common.exception.ErrorCode;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 角色与权限配置单测：内置角色保护、manager 锁定、权限点校验、启停/删除约束、保护规则触发。
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
@DisplayName("M-05 角色与权限配置")
class RoleServiceImplTest {

    @Mock
    private RoleMapper roleMapper;

    @Mock
    private RolePermissionMapper rolePermissionMapper;

    @Mock
    private UserRoleMapper userRoleMapper;

    @Mock
    private ManageableAccountGuard guard;

    private RoleServiceImpl service;

    @BeforeAll
    static void initEntityCaches() {
        AuthTestSupport.initEntityCaches();
    }

    @BeforeEach
    void setUp() {
        service = new RoleServiceImpl(roleMapper, rolePermissionMapper, userRoleMapper, guard);
    }

    private RoleEntity role(String id, String code, int isSystem, int status, String dataScope) {
        RoleEntity role = new RoleEntity();
        role.setId(id);
        role.setRoleCode(code);
        role.setRoleName(code);
        role.setIsSystem(isSystem);
        role.setStatus(status);
        role.setDataScope(dataScope);
        role.setSortNo(isSystem == 1 ? 10 : 100);
        return role;
    }

    private RolePermissionEntity perm(String roleId, String code) {
        RolePermissionEntity row = new RolePermissionEntity();
        row.setRoleId(roleId);
        row.setPermCode(code);
        return row;
    }

    private UserRoleEntity link(String userId, String roleId) {
        UserRoleEntity link = new UserRoleEntity();
        link.setUserId(userId);
        link.setRoleId(roleId);
        return link;
    }

    @Test
    @DisplayName("角色列表：manager 权限数为全部 23，自定义按关联表计数，用户数按绑定计数")
    void shouldListRolesWithCounts() {
        RoleEntity manager = role("role_manager", "manager", 1, 1, "ALL");
        RoleEntity member = role("role_member", "member", 1, 1, "OWN");
        when(roleMapper.selectList(any())).thenReturn(Arrays.asList(manager, member));
        when(userRoleMapper.selectList(any())).thenReturn(Arrays.asList(link("u1", "role_member"), link("u2", "role_member")));
        when(rolePermissionMapper.selectList(any())).thenReturn(Arrays.asList(
                perm("role_member", "task:view"), perm("role_member", "task:update")));

        List<RoleVO> list = service.list();

        assertEquals(2, list.size());
        assertEquals(Integer.valueOf(PermissionEnum.configurableCodes().size()), list.get(0).getPermCount());
        assertEquals(Integer.valueOf(0), list.get(0).getUserCount());
        assertEquals(Integer.valueOf(2), list.get(1).getPermCount());
        assertEquals(Integer.valueOf(2), list.get(1).getUserCount());
        assertEquals("仅本人相关", list.get(1).getDataScopeDesc());
    }

    @Test
    @DisplayName("角色详情：manager 返回全部可配置权限点")
    void shouldReturnAllPermissionsForManager() {
        when(roleMapper.selectById("role_manager")).thenReturn(role("role_manager", "manager", 1, 1, "ALL"));

        RoleDetailVO detail = service.detail("role_manager");

        assertEquals(23, detail.getPermissionCodes().size());
        assertEquals("ALL", detail.getDataScope());
    }

    @Test
    @DisplayName("权限树为 7 组共 23 个权限点，不含 auth:login")
    void shouldBuildPermissionTree() {
        List<PermissionGroupVO> tree = service.permissionTree();

        assertEquals(7, tree.size());
        int total = 0;
        for (PermissionGroupVO group : tree) {
            total += group.getPermissions().size();
            for (PermissionGroupVO.PermissionItemVO item : group.getPermissions()) {
                assertTrue(!"auth:login".equals(item.getPermCode()));
            }
        }
        assertEquals(23, total);
    }

    @Test
    @DisplayName("仅返回启用角色选项")
    void shouldListEnabledOptions() {
        when(roleMapper.selectList(any())).thenReturn(Collections.singletonList(role("role_member", "member", 1, 1, "OWN")));

        assertEquals(1, service.options().size());
        assertEquals("member", service.options().get(0).getRoleCode());
    }

    @Test
    @DisplayName("新建角色：编码非法 1001、重复 1004、权限点非法 1001")
    void shouldValidateCreate() {
        RoleSaveDTO badCode = save(null, "Bad-Code", "测试人员", "OWN", Collections.singletonList("task:view"));
        assertEquals(ErrorCode.PARAM_INVALID.getCode(),
                assertThrows(BizException.class, () -> service.create(badCode)).getCode());

        RoleSaveDTO dup = save(null, "tester", "测试人员", "OWN", Collections.singletonList("task:view"));
        when(roleMapper.selectList(any())).thenReturn(Collections.singletonList(role("r9", "tester", 0, 1, "OWN")));
        assertEquals(ErrorCode.DUPLICATE.getCode(),
                assertThrows(BizException.class, () -> service.create(dup)).getCode());

        when(roleMapper.selectList(any())).thenReturn(Collections.emptyList());
        RoleSaveDTO badPerm = save(null, "tester", "测试人员", "OWN", Collections.singletonList("nope:perm"));
        assertEquals(ErrorCode.PARAM_INVALID.getCode(),
                assertThrows(BizException.class, () -> service.create(badPerm)).getCode());
    }

    @Test
    @DisplayName("新建自定义角色成功：写入角色与权限点，isSystem=0、启用")
    void shouldCreateCustomRole() {
        when(roleMapper.selectList(any())).thenReturn(Collections.emptyList());
        when(roleMapper.selectById(any())).thenReturn(role("new-id", "tester", 0, 1, "OWN"));
        when(rolePermissionMapper.selectList(any())).thenReturn(Arrays.asList(
                perm("new-id", "task:view"), perm("new-id", "milestone:view")));
        RoleSaveDTO dto = save(null, "tester", "测试人员", "OWN", Arrays.asList("task:view", "milestone:view"));

        RoleDetailVO detail = service.create(dto);

        ArgumentCaptor<RoleEntity> captor = ArgumentCaptor.forClass(RoleEntity.class);
        verify(roleMapper).insert(captor.capture());
        assertEquals("tester", captor.getValue().getRoleCode());
        assertEquals(Integer.valueOf(0), captor.getValue().getIsSystem());
        assertEquals(Integer.valueOf(1), captor.getValue().getStatus());
        verify(rolePermissionMapper, times(2)).insert(any(RolePermissionEntity.class));
        assertEquals(2, detail.getPermissionCodes().size());
    }

    @Test
    @DisplayName("修改 manager 角色被拒绝（1001）")
    void shouldRejectUpdatingManager() {
        when(roleMapper.selectById("role_manager")).thenReturn(role("role_manager", "manager", 1, 1, "ALL"));
        RoleSaveDTO dto = save("role_manager", null, "系统管理员", "ALL", Arrays.asList("task:view"));

        BizException ex = assertThrows(BizException.class, () -> service.update(dto));

        assertEquals(ErrorCode.PARAM_INVALID.getCode(), ex.getCode());
        verify(roleMapper, never()).update(any(), any());
    }

    @Test
    @DisplayName("更新自定义角色：重建权限点并触发管理能力保护")
    void shouldUpdateCustomRole() {
        RoleEntity custom = role("r1", "tester", 0, 1, "OWN");
        when(roleMapper.selectById("r1")).thenReturn(custom);
        RoleSaveDTO dto = save("r1", null, "测试人员", "ALL", Collections.singletonList("task:view"));

        service.update(dto);

        verify(roleMapper).update(isNull(), any());
        verify(rolePermissionMapper).delete(any());
        verify(rolePermissionMapper).insert(any(RolePermissionEntity.class));
        verify(guard).assertManageableExists();
    }

    @Test
    @DisplayName("内置角色不可停用/启用、不可删除；有账号绑定的自定义角色不可停用/删除")
    void shouldProtectBuiltinAndBoundRoles() {
        when(roleMapper.selectById("role_member")).thenReturn(role("role_member", "member", 1, 1, "OWN"));
        RoleStatusDTO status = new RoleStatusDTO();
        status.setRoleId("role_member");
        status.setStatus(0);
        assertEquals(ErrorCode.PARAM_INVALID.getCode(),
                assertThrows(BizException.class, () -> service.setStatus(status)).getCode());
        assertEquals(ErrorCode.PARAM_INVALID.getCode(),
                assertThrows(BizException.class, () -> service.delete("role_member")).getCode());

        RoleEntity custom = role("r1", "tester", 0, 1, "OWN");
        when(roleMapper.selectById("r1")).thenReturn(custom);
        when(userRoleMapper.selectList(any())).thenReturn(Collections.singletonList(link("u1", "r1")));
        RoleStatusDTO customStatus = new RoleStatusDTO();
        customStatus.setRoleId("r1");
        customStatus.setStatus(0);
        assertTrue(assertThrows(BizException.class, () -> service.setStatus(customStatus))
                .getMessage().contains("请先调整账号角色"));
        assertTrue(assertThrows(BizException.class, () -> service.delete("r1"))
                .getMessage().contains("请先调整账号角色"));
    }

    @Test
    @DisplayName("停用无绑定的自定义角色成功并触发保护；删除无绑定自定义角色成功")
    void shouldDisableAndDeleteUnboundCustomRole() {
        RoleEntity custom = role("r1", "tester", 0, 1, "OWN");
        when(roleMapper.selectById("r1")).thenReturn(custom);
        when(userRoleMapper.selectList(any())).thenReturn(new ArrayList<>());
        RoleStatusDTO status = new RoleStatusDTO();
        status.setRoleId("r1");
        status.setStatus(0);

        service.setStatus(status);
        verify(roleMapper).update(isNull(), any());
        verify(guard).assertManageableExists();

        service.delete("r1");
        verify(rolePermissionMapper).delete(any());
        verify(roleMapper).deleteById("r1");
    }

    private RoleSaveDTO save(String roleId, String code, String name, String dataScope, List<String> perms) {
        RoleSaveDTO dto = new RoleSaveDTO();
        dto.setRoleId(roleId);
        dto.setRoleCode(code);
        dto.setRoleName(name);
        dto.setDataScope(dataScope);
        dto.setPermissionCodes(perms);
        return dto;
    }
}
