package com.team.capacity.auth;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.team.capacity.auth.context.AuthContext;
import com.team.capacity.auth.dto.UserBindPersonDTO;
import com.team.capacity.auth.dto.UserCreateDTO;
import com.team.capacity.auth.dto.UserListQueryDTO;
import com.team.capacity.auth.dto.UserUpdateRolesDTO;
import com.team.capacity.auth.entity.RoleEntity;
import com.team.capacity.auth.entity.UserAccountEntity;
import com.team.capacity.auth.entity.UserRoleEntity;
import com.team.capacity.auth.mapper.RoleMapper;
import com.team.capacity.auth.mapper.UserAccountMapper;
import com.team.capacity.auth.mapper.UserRoleMapper;
import com.team.capacity.auth.service.ManageableAccountGuard;
import com.team.capacity.auth.service.impl.UserAccountServiceImpl;
import com.team.capacity.auth.support.PasswordHasher;
import com.team.capacity.auth.vo.BatchCreateResultVO;
import com.team.capacity.auth.vo.UserAccountVO;
import com.team.capacity.auth.vo.UserCreateResultVO;
import com.team.capacity.auth.vo.UserResetPasswordVO;
import com.team.capacity.auth.vo.UserStatsVO;
import com.team.capacity.common.api.PageResult;
import com.team.capacity.common.exception.BizException;
import com.team.capacity.common.exception.ErrorCode;
import com.team.capacity.person.service.PersonQueryService;
import com.team.capacity.person.vo.PersonBriefVO;
import com.team.capacity.person.vo.PersonVO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 账号管理单测：列表装配、新建（随机密码/唯一/人员绑定/角色校验）、改角色、重置密码、启停用与批量建号。
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
@DisplayName("M-05 账号管理")
class UserAccountServiceImplTest {

    @Mock
    private UserAccountMapper userAccountMapper;

    @Mock
    private UserRoleMapper userRoleMapper;

    @Mock
    private RoleMapper roleMapper;

    @Mock
    private PersonQueryService personQueryService;

    @Mock
    private ManageableAccountGuard guard;

    private UserAccountServiceImpl service;

    @BeforeAll
    static void initEntityCaches() {
        AuthTestSupport.initEntityCaches();
    }

    @BeforeEach
    void setUp() {
        service = new UserAccountServiceImpl(userAccountMapper, userRoleMapper, roleMapper, personQueryService, guard);
        AuthContext.set(AuthTestSupport.allScopeUser("account:manage"));
    }

    @AfterEach
    void tearDown() {
        AuthContext.clear();
    }

    private UserAccountEntity account(String id, String username, String personId, int status) {
        UserAccountEntity account = new UserAccountEntity();
        account.setId(id);
        account.setUsername(username);
        account.setPersonId(personId);
        account.setStatus(status);
        account.setMustChangePwd(0);
        account.setTokenVersion(2);
        account.setCreatedAt(LocalDateTime.now());
        return account;
    }

    private RoleEntity role(String id, String code, int status) {
        RoleEntity role = new RoleEntity();
        role.setId(id);
        role.setRoleCode(code);
        role.setRoleName("角色-" + code);
        role.setStatus(status);
        role.setSortNo(30);
        return role;
    }

    private UserRoleEntity link(String userId, String roleId) {
        UserRoleEntity link = new UserRoleEntity();
        link.setUserId(userId);
        link.setRoleId(roleId);
        return link;
    }

    private UserCreateDTO createDto(String username, String password, String personId, String... roleIds) {
        UserCreateDTO dto = new UserCreateDTO();
        dto.setUsername(username);
        dto.setPassword(password);
        dto.setPersonId(personId);
        dto.setRoleIds(Arrays.asList(roleIds));
        return dto;
    }

    @Test
    @DisplayName("列表：装配人员姓名与多角色标签")
    void shouldListWithPersonAndRoles() {
        UserAccountEntity row = account("u1", "zhangsan", "p1", 1);
        Page<UserAccountEntity> page = new Page<>(1, 20);
        page.setRecords(Collections.singletonList(row));
        page.setTotal(1);
        when(userAccountMapper.selectPage(any(), any())).thenReturn(page);
        when(userRoleMapper.selectList(any())).thenReturn(Collections.singletonList(link("u1", "role_member")));
        when(roleMapper.selectList(any())).thenReturn(Collections.singletonList(role("role_member", "member", 1)));
        Map<String, PersonBriefVO> persons = new HashMap<>();
        persons.put("p1", new PersonBriefVO("p1", "张三", 1));
        when(personQueryService.mapByIds(any())).thenReturn(persons);

        PageResult<UserAccountVO> result = service.list(new UserListQueryDTO());

        assertEquals(1L, result.getTotal());
        UserAccountVO vo = result.getList().get(0);
        assertEquals("zhangsan", vo.getUsername());
        assertEquals("张三", vo.getPersonName());
        assertEquals(Boolean.FALSE, vo.getPersonDeleted());
        assertEquals(1, vo.getRoles().size());
        assertEquals("member", vo.getRoles().get(0).getRoleCode());
        assertEquals(Boolean.FALSE, vo.getMustChangePwd());
    }

    @Test
    @DisplayName("新建账号：密码留空生成随机初始密码一次性返回，强制改密、启用、写入角色")
    void shouldCreateWithGeneratedPassword() {
        when(userAccountMapper.selectList(any())).thenReturn(Collections.emptyList());
        when(roleMapper.selectList(any())).thenReturn(Collections.singletonList(role("role_member", "member", 1)));

        UserCreateResultVO result = service.create(createDto("ZhangSan", null, null, "role_member"));

        assertNotNull(result.getUserId());
        assertEquals("zhangsan", result.getUsername());
        assertNotNull(result.getInitialPassword());
        assertEquals(16, result.getInitialPassword().length());
        assertNull(PasswordHasher.validate(result.getInitialPassword(), result.getUsername()));
        ArgumentCaptor<UserAccountEntity> captor = ArgumentCaptor.forClass(UserAccountEntity.class);
        verify(userAccountMapper).insert(captor.capture());
        UserAccountEntity created = captor.getValue();
        assertEquals("zhangsan", created.getUsername());
        assertTrue(PasswordHasher.matches(result.getInitialPassword(), created.getPasswordHash()));
        assertEquals(Integer.valueOf(1), created.getMustChangePwd());
        assertEquals(Integer.valueOf(1), created.getStatus());
        verify(userRoleMapper).insert(any(UserRoleEntity.class));
    }

    @Test
    @DisplayName("新建账号：指定密码需满足策略；不合规 1001")
    void shouldValidateGivenPassword() {
        when(userAccountMapper.selectList(any())).thenReturn(Collections.emptyList());
        when(roleMapper.selectList(any())).thenReturn(Collections.singletonList(role("role_member", "member", 1)));

        BizException ex = assertThrows(BizException.class,
                () -> service.create(createDto("lisi", "abcdefgh", null, "role_member")));

        assertEquals(ErrorCode.PARAM_INVALID.getCode(), ex.getCode());
        assertTrue(ex.getMessage().contains("强口令须同时包含"));
        verify(userAccountMapper, never()).insert(any(UserAccountEntity.class));

        UserCreateResultVO ok = service.create(createDto("lisi", "Abcdef12@", null, "role_member"));
        assertEquals("lisi", ok.getUsername());
        assertNull(ok.getInitialPassword(), "指定密码时不返回初始密码");
    }

    @Test
    @DisplayName("新建账号：账号名重复 1004；角色停用 1001")
    void shouldRejectDuplicateUsernameAndDisabledRole() {
        when(userAccountMapper.selectList(any())).thenReturn(Collections.singletonList(account("u1", "zhangsan", null, 1)));
        assertEquals(ErrorCode.DUPLICATE.getCode(),
                assertThrows(BizException.class, () -> service.create(createDto("zhangsan", null, null, "role_member"))).getCode());

        when(userAccountMapper.selectList(any())).thenReturn(Collections.emptyList());
        when(roleMapper.selectList(any())).thenReturn(Collections.singletonList(role("role_x", "x", 0)));
        assertEquals(ErrorCode.PARAM_INVALID.getCode(),
                assertThrows(BizException.class, () -> service.create(createDto("lisi", null, null, "role_x"))).getCode());
    }

    @Test
    @DisplayName("新建账号：人员已绑定账号 1004；人员离场 1001")
    void shouldValidatePersonBinding() {
        when(userAccountMapper.selectList(any())).thenReturn(Collections.emptyList(),
                Collections.singletonList(account("u1", "old", "p1", 1)));
        when(roleMapper.selectList(any())).thenReturn(Collections.singletonList(role("role_member", "member", 1)));
        PersonVO active = new PersonVO();
        active.setPersonId("p1");
        active.setPersonName("张三");
        active.setPersonType(1);
        active.setStatus(1);
        when(personQueryService.getById("p1")).thenReturn(active);

        BizException bound = assertThrows(BizException.class,
                () -> service.create(createDto("zhangsan", null, "p1", "role_member")));
        assertEquals(ErrorCode.DUPLICATE.getCode(), bound.getCode());
        assertEquals("该人员已绑定账号", bound.getMessage());

        when(userAccountMapper.selectList(any())).thenReturn(Collections.emptyList());
        PersonVO left = new PersonVO();
        left.setPersonId("p2");
        left.setPersonType(1);
        left.setStatus(2);
        when(personQueryService.getById("p2")).thenReturn(left);
        BizException inactive = assertThrows(BizException.class,
                () -> service.create(createDto("lisi", null, "p2", "role_member")));
        assertEquals(ErrorCode.PARAM_INVALID.getCode(), inactive.getCode());
    }

    @Test
    @DisplayName("修改账号角色：全量替换并触发管理能力保护")
    void shouldUpdateRoles() {
        when(userAccountMapper.selectById("u1")).thenReturn(account("u1", "zhangsan", null, 1));
        when(roleMapper.selectList(any())).thenReturn(Arrays.asList(
                role("role_member", "member", 1), role("role_team_leader", "team_leader", 1)));
        UserUpdateRolesDTO dto = new UserUpdateRolesDTO();
        dto.setUserId("u1");
        dto.setRoleIds(Arrays.asList("role_member", "role_team_leader"));

        assertEquals(2, service.updateRoles(dto).size());

        verify(userRoleMapper).delete(any());
        verify(userRoleMapper, times(2)).insert(any(UserRoleEntity.class));
        verify(guard).assertManageableExists();
    }

    @Test
    @DisplayName("修改角色：账号不存在 1005；角色不存在 1001")
    void shouldRejectMissingAccountOrRole() {
        when(userAccountMapper.selectById("none")).thenReturn(null);
        UserUpdateRolesDTO dto = new UserUpdateRolesDTO();
        dto.setUserId("none");
        dto.setRoleIds(Collections.singletonList("r1"));
        assertEquals(ErrorCode.NOT_FOUND.getCode(),
                assertThrows(BizException.class, () -> service.updateRoles(dto)).getCode());

        when(userAccountMapper.selectById("u1")).thenReturn(account("u1", "zhangsan", null, 1));
        when(roleMapper.selectList(any())).thenReturn(Collections.emptyList());
        dto.setUserId("u1");
        assertEquals(ErrorCode.PARAM_INVALID.getCode(),
                assertThrows(BizException.class, () -> service.updateRoles(dto)).getCode());
    }

    @Test
    @DisplayName("修改角色：允许空数组清空角色；null 仍报 1001")
    void shouldClearRoles() {
        when(userAccountMapper.selectById("u1")).thenReturn(account("u1", "lisi", null, 1));
        UserUpdateRolesDTO dto = new UserUpdateRolesDTO();
        dto.setUserId("u1");
        dto.setRoleIds(Collections.emptyList());

        assertTrue(service.updateRoles(dto).isEmpty());
        verify(userRoleMapper).delete(any());
        verify(userRoleMapper, never()).insert(any(UserRoleEntity.class));
        verify(guard).assertManageableExists();

        dto.setRoleIds(null);
        assertEquals(ErrorCode.PARAM_INVALID.getCode(),
                assertThrows(BizException.class, () -> service.updateRoles(dto)).getCode());
    }

    @Test
    @DisplayName("删除账号：先清理角色关联再删除账号并触发管理能力保护")
    void shouldDeleteAccount() {
        when(userAccountMapper.selectById("u1")).thenReturn(account("u1", "wanger", "p1", 1));

        service.delete("u1");

        InOrder order = inOrder(userRoleMapper, userAccountMapper, guard);
        order.verify(userRoleMapper).delete(any());
        order.verify(userAccountMapper).deleteById("u1");
        order.verify(guard).assertManageableExists();
    }

    @Test
    @DisplayName("删除账号：禁删当前登录账号 1001、不存在 1005")
    void shouldRejectInvalidDelete() {
        when(userAccountMapper.selectById("uid-admin")).thenReturn(account("uid-admin", "admin", null, 1));
        BizException self = assertThrows(BizException.class, () -> service.delete("uid-admin"));
        assertEquals(ErrorCode.PARAM_INVALID.getCode(), self.getCode());
        assertTrue(self.getMessage().contains("不能删除当前登录账号"));
        verify(userAccountMapper, never()).deleteById("uid-admin");

        when(userAccountMapper.selectById("none")).thenReturn(null);
        assertEquals(ErrorCode.NOT_FOUND.getCode(),
                assertThrows(BizException.class, () -> service.delete("none")).getCode());
    }

    @Test
    @DisplayName("删除账号：删除后不再存在可管理账号时抛 1001（事务回滚）")
    void shouldRejectDeleteLastManageableAccount() {
        when(userAccountMapper.selectById("u1")).thenReturn(account("u1", "admin2", null, 1));
        doThrow(new BizException(ErrorCode.PARAM_INVALID, "至少保留一个同时拥有账号管理与角色权限管理权限的启用账号"))
                .when(guard).assertManageableExists();

        BizException ex = assertThrows(BizException.class, () -> service.delete("u1"));
        assertEquals(ErrorCode.PARAM_INVALID.getCode(), ex.getCode());
        verify(userRoleMapper).delete(any());
        verify(userAccountMapper).deleteById("u1");
    }

    @Test
    @DisplayName("重置密码：返回随机临时密码与账号 ID，并更新密码/版本/清锁")
    void shouldResetPassword() {
        when(userAccountMapper.selectById("u1")).thenReturn(account("u1", "zhangsan", null, 1));

        UserResetPasswordVO result = service.resetPassword("u1");

        assertEquals("u1", result.getUserId());
        assertNotNull(result.getTempPassword());
        assertNull(PasswordHasher.validate(result.getTempPassword(), "zhangsan"));
        verify(userAccountMapper).update(isNull(), any());
    }

    @Test
    @DisplayName("启停用：不能停用自己；停用他人时令牌版本 +1 并触发保护")
    void shouldSetStatusWithSelfProtection() {
        AuthContext.set(AuthTestSupport.allScopeUser("account:manage"));
        UserAccountEntity self = account("uid-admin", "admin", null, 1);
        when(userAccountMapper.selectById("uid-admin")).thenReturn(self);

        BizException ex = assertThrows(BizException.class, () -> service.setStatus("uid-admin", 0));
        assertEquals(ErrorCode.PARAM_INVALID.getCode(), ex.getCode());
        verify(userAccountMapper, never()).updateById(any());

        AuthContext.set(AuthTestSupport.allScopeUser("account:manage"));
        UserAccountEntity other = account("u2", "lisi", null, 1);
        other.setTokenVersion(4);
        when(userAccountMapper.selectById("u2")).thenReturn(other);

        service.setStatus("u2", 0);

        ArgumentCaptor<UserAccountEntity> captor = ArgumentCaptor.forClass(UserAccountEntity.class);
        verify(userAccountMapper).updateById(captor.capture());
        assertEquals(Integer.valueOf(0), captor.getValue().getStatus());
        assertEquals(Integer.valueOf(5), captor.getValue().getTokenVersion());
        verify(guard).assertManageableExists();
    }

    @Test
    @DisplayName("批量创建：仅为未绑定账号的在岗人员创建 member 账号，返回一次性初始密码")
    void shouldBatchCreateForUnboundActivePersons() {
        when(personQueryService.listActiveSelfBrief()).thenReturn(Arrays.asList(
                new PersonBriefVO("p1", "张三", 1), new PersonBriefVO("p2", "李四", 1)));
        UserAccountEntity bound = account("u1", "uzhangsan", "p1", 1);
        when(userAccountMapper.selectList(any())).thenReturn(Collections.singletonList(bound));
        when(roleMapper.selectOne(any())).thenReturn(role("role_member", "member", 1));

        BatchCreateResultVO result = service.batchCreate();

        assertEquals(Integer.valueOf(1), result.getCreated());
        assertEquals(1, result.getAccounts().size());
        BatchCreateResultVO.AccountItem item = result.getAccounts().get(0);
        assertEquals("李四", item.getPersonName());
        assertEquals("lisi", item.getUsername());
        assertNotNull(item.getInitialPassword());
        assertEquals(16, item.getInitialPassword().length());
        assertNull(PasswordHasher.validate(item.getInitialPassword(), item.getUsername()));
        ArgumentCaptor<UserAccountEntity> captor = ArgumentCaptor.forClass(UserAccountEntity.class);
        verify(userAccountMapper).insert(captor.capture());
        assertEquals("p2", captor.getValue().getPersonId());
        assertEquals(Integer.valueOf(1), captor.getValue().getMustChangePwd());
        verify(userRoleMapper).insert(any(UserRoleEntity.class));
    }

    @Test
    @DisplayName("批量创建：同名人员按姓名拼音 + 01 序号生成唯一账号名")
    void shouldBatchCreateWithPinyinAndSequence() {
        when(personQueryService.listActiveSelfBrief()).thenReturn(Arrays.asList(
                new PersonBriefVO("p1", "王二", 1), new PersonBriefVO("p2", "王二", 1)));
        when(userAccountMapper.selectList(any())).thenReturn(Collections.emptyList());
        when(roleMapper.selectOne(any())).thenReturn(role("role_member", "member", 1));

        BatchCreateResultVO result = service.batchCreate();

        assertEquals(Integer.valueOf(2), result.getCreated());
        assertEquals("wanger", result.getAccounts().get(0).getUsername());
        assertEquals("wanger01", result.getAccounts().get(1).getUsername());
        for (BatchCreateResultVO.AccountItem item : result.getAccounts()) {
            assertEquals(16, item.getInitialPassword().length());
            assertNull(PasswordHasher.validate(item.getInitialPassword(), item.getUsername()));
        }
    }

    @Test
    @DisplayName("修改绑定人员：未绑定时可绑定在岗人员，绑定人已绑他人 1004，离场 1001")
    void shouldUpdatePersonBinding() {
        UserAccountEntity account = account("u1", "leader01", null, 1);
        when(userAccountMapper.selectById("u1")).thenReturn(account);
        PersonVO active = new PersonVO();
        active.setPersonId("p1");
        active.setPersonName("张三");
        active.setPersonType(1);
        active.setStatus(1);
        when(personQueryService.getById("p1")).thenReturn(active);
        when(userAccountMapper.selectList(any())).thenReturn(Collections.emptyList());

        UserBindPersonDTO bind = new UserBindPersonDTO();
        bind.setUserId("u1");
        bind.setPersonId("p1");
        service.updatePerson(bind);

        verify(userAccountMapper).update(isNull(), any());

        // 已被其他账号绑定：1004
        when(userAccountMapper.selectList(any())).thenReturn(Collections.singletonList(account("u2", "other", "p1", 1)));
        BizException bound = assertThrows(BizException.class, () -> service.updatePerson(bind));
        assertEquals(ErrorCode.DUPLICATE.getCode(), bound.getCode());
        assertEquals("该人员已绑定账号", bound.getMessage());

        // 离场人员：1001
        PersonVO left = new PersonVO();
        left.setPersonId("p2");
        left.setPersonType(1);
        left.setStatus(2);
        when(personQueryService.getById("p2")).thenReturn(left);
        UserBindPersonDTO bindLeft = new UserBindPersonDTO();
        bindLeft.setUserId("u1");
        bindLeft.setPersonId("p2");
        BizException inactive = assertThrows(BizException.class, () -> service.updatePerson(bindLeft));
        assertEquals(ErrorCode.PARAM_INVALID.getCode(), inactive.getCode());
    }

    @Test
    @DisplayName("修改绑定人员：解绑不校验人员；绑定未变化直接返回；账号不存在 1005")
    void shouldUnbindAndBeIdempotent() {
        UserAccountEntity bound = account("u1", "member01", "p1", 1);
        when(userAccountMapper.selectById("u1")).thenReturn(bound);

        UserBindPersonDTO unbind = new UserBindPersonDTO();
        unbind.setUserId("u1");
        unbind.setPersonId("");
        service.updatePerson(unbind);
        verify(userAccountMapper).update(isNull(), any());
        verify(personQueryService, never()).getById(any());

        // 绑定未变化：不更新
        UserBindPersonDTO same = new UserBindPersonDTO();
        same.setUserId("u1");
        same.setPersonId("p1");
        service.updatePerson(same);
        verify(userAccountMapper, times(1)).update(isNull(), any());

        // 账号不存在：1005
        UserBindPersonDTO missing = new UserBindPersonDTO();
        missing.setUserId("none");
        assertEquals(ErrorCode.NOT_FOUND.getCode(),
                assertThrows(BizException.class, () -> service.updatePerson(missing)).getCode());
    }

    @Test
    @DisplayName("统计：返回总数/启用/停用/待改密；Mapper 返回 null 时给 0")
    void shouldReturnStats() {
        UserStatsVO stats = new UserStatsVO();
        stats.setTotal(7L);
        stats.setEnabledCount(4L);
        stats.setDisabledCount(3L);
        stats.setMustChangePwdCount(2L);
        when(userAccountMapper.selectStats()).thenReturn(stats);
        assertEquals(Long.valueOf(7L), service.stats().getTotal());
        assertEquals(Long.valueOf(2L), service.stats().getMustChangePwdCount());

        when(userAccountMapper.selectStats()).thenReturn(null);
        assertEquals(Long.valueOf(0L), service.stats().getTotal());
    }

    @Test
    @DisplayName("批量创建：只取在岗自有人员，外援不建号（Q-M05-04）")
    void shouldBatchCreateOnlyFromActiveSelfPersons() {
        when(personQueryService.listActiveSelfBrief()).thenReturn(Collections.singletonList(
                new PersonBriefVO("p1", "王二", 1)));
        when(userAccountMapper.selectList(any())).thenReturn(Collections.emptyList());
        when(roleMapper.selectOne(any())).thenReturn(role("role_member", "member", 1));

        BatchCreateResultVO result = service.batchCreate();

        assertEquals(Integer.valueOf(1), result.getCreated());
        assertEquals("王二", result.getAccounts().get(0).getPersonName());
        assertEquals("wanger", result.getAccounts().get(0).getUsername());
        verify(personQueryService).listActiveSelfBrief();
        verify(personQueryService, never()).listActiveBrief();
    }

    @Test
    @DisplayName("新建账号：绑定外援人员 1001，不落库")
    void shouldRejectOutsourcePersonOnCreate() {
        when(userAccountMapper.selectList(any())).thenReturn(Collections.emptyList());
        when(roleMapper.selectList(any())).thenReturn(Collections.singletonList(role("role_member", "member", 1)));
        PersonVO outsource = new PersonVO();
        outsource.setPersonId("p-out");
        outsource.setPersonName("刘洋");
        outsource.setPersonType(2);
        outsource.setStatus(1);
        when(personQueryService.getById("p-out")).thenReturn(outsource);

        BizException ex = assertThrows(BizException.class,
                () -> service.create(createDto("liuyang", null, "p-out", "role_member")));

        assertEquals(ErrorCode.PARAM_INVALID.getCode(), ex.getCode());
        assertTrue(ex.getMessage().contains("外援人员不能绑定账号"));
        verify(userAccountMapper, never()).insert(any(UserAccountEntity.class));
    }

    @Test
    @DisplayName("修改绑定人员：绑定外援人员 1001，原绑定关系不变")
    void shouldRejectOutsourcePersonOnUpdatePerson() {
        UserAccountEntity account = account("u1", "leader01", "p1", 1);
        when(userAccountMapper.selectById("u1")).thenReturn(account);
        PersonVO outsource = new PersonVO();
        outsource.setPersonId("p-out");
        outsource.setPersonName("周杰");
        outsource.setPersonType(2);
        outsource.setStatus(1);
        when(personQueryService.getById("p-out")).thenReturn(outsource);

        UserBindPersonDTO bind = new UserBindPersonDTO();
        bind.setUserId("u1");
        bind.setPersonId("p-out");

        BizException ex = assertThrows(BizException.class, () -> service.updatePerson(bind));

        assertEquals(ErrorCode.PARAM_INVALID.getCode(), ex.getCode());
        assertTrue(ex.getMessage().contains("外援人员不能绑定账号"));
        verify(userAccountMapper, never()).update(isNull(), any());
    }
}
