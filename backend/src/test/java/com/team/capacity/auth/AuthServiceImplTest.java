package com.team.capacity.auth;

import com.team.capacity.auth.config.TeamAuthProperties;
import com.team.capacity.auth.context.AuthContext;
import com.team.capacity.auth.context.AuthUser;
import com.team.capacity.auth.dto.LoginDTO;
import com.team.capacity.auth.dto.PasswordChangeDTO;
import com.team.capacity.auth.entity.UserAccountEntity;
import com.team.capacity.auth.mapper.UserAccountMapper;
import com.team.capacity.auth.service.AuthSnapshotLoader;
import com.team.capacity.auth.service.impl.AuthServiceImpl;
import com.team.capacity.auth.support.JwtTokenProvider;
import com.team.capacity.auth.support.PasswordHasher;
import com.team.capacity.auth.vo.LoginVO;
import com.team.capacity.common.exception.BizException;
import com.team.capacity.common.exception.ErrorCode;
import com.team.capacity.person.service.PersonQueryService;
import com.team.capacity.person.vo.PersonVO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 认证服务单测：登录成功/失败/锁定/停用/人员不可用/无角色、当前用户、改密与令牌版本。
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("M-05 认证服务")
class AuthServiceImplTest {

    @Mock
    private JwtTokenProvider jwtTokenProvider;

    @Mock
    private UserAccountMapper userAccountMapper;

    @Mock
    private PersonQueryService personQueryService;

    @Mock
    private AuthSnapshotLoader snapshotLoader;

    private TeamAuthProperties properties;

    private AuthServiceImpl authService;

    @BeforeAll
    static void initEntityCaches() {
        AuthTestSupport.initEntityCaches();
    }

    @BeforeEach
    void setUp() {
        properties = AuthTestSupport.validProperties();
        authService = new AuthServiceImpl(jwtTokenProvider, properties, userAccountMapper, personQueryService, snapshotLoader);
    }

    @AfterEach
    void tearDown() {
        AuthContext.clear();
    }

    private UserAccountEntity account() {
        UserAccountEntity account = new UserAccountEntity();
        account.setId("uid-1");
        account.setUsername("zhangsan");
        account.setPasswordHash(PasswordHasher.hash("Abcd1234@"));
        account.setStatus(1);
        account.setMustChangePwd(0);
        account.setTokenVersion(2);
        account.setFailedCount(0);
        return account;
    }

    private LoginDTO dto(String username, String password) {
        LoginDTO dto = new LoginDTO();
        dto.setUsername(username);
        dto.setPassword(password);
        return dto;
    }

    private AuthUser signedInUser() {
        AuthUser user = AuthTestSupport.ownScopeMember("p1", "task:view", "task:workload");
        user.setUserId("uid-1");
        user.setUsername("zhangsan");
        return user;
    }

    @Test
    @DisplayName("账号密码正确登录成功：签发令牌，返回角色/权限并集/数据范围，清零失败计数")
    void shouldLoginSuccessfully() {
        UserAccountEntity account = account();
        AuthUser user = signedInUser();
        when(userAccountMapper.selectOne(any())).thenReturn(account);
        when(snapshotLoader.buildAuthUser(account, null)).thenReturn(user);
        when(jwtTokenProvider.createToken("uid-1", 2)).thenReturn("token-abc");
        when(jwtTokenProvider.expiresAt(any(LocalDateTime.class))).thenReturn(LocalDateTime.now().plusHours(12));

        LoginVO vo = authService.login(dto(" ZhangSan ", "Abcd1234@"));

        assertEquals("token-abc", vo.getToken());
        assertNotNull(vo.getExpiresAt());
        assertEquals("uid-1", vo.getUserId());
        assertEquals("zhangsan", vo.getUsername());
        assertEquals("OWN", vo.getDataScope());
        assertEquals(Boolean.FALSE, vo.getMustChangePwd());
        assertTrue(vo.getPermissions().contains("task:view"));
        assertEquals(1, vo.getRoles().size());
        verify(userAccountMapper).resetFailedOnSuccess(eq("uid-1"), any(LocalDateTime.class));
    }

    @Test
    @DisplayName("账号不存在与密码错误返回同一文案，不泄露账号是否存在")
    void shouldRejectUnknownAccount() {
        when(userAccountMapper.selectOne(any())).thenReturn(null);

        BizException ex = assertThrows(BizException.class, () -> authService.login(dto("nobody", "Abcd1234@")));

        assertEquals(ErrorCode.LOGIN_FAILED.getCode(), ex.getCode());
        assertEquals("账号或密码错误", ex.getMessage());
        verify(userAccountMapper, never()).incrementFailedCount(any(), anyInt(), any(), any());
    }

    @Test
    @DisplayName("密码错误：失败计数 +1 并返回 1010")
    void shouldIncrementFailureOnWrongPassword() {
        when(userAccountMapper.selectOne(any())).thenReturn(account());

        BizException ex = assertThrows(BizException.class, () -> authService.login(dto("zhangsan", "Wrong12345")));

        assertEquals(ErrorCode.LOGIN_FAILED.getCode(), ex.getCode());
        assertEquals("账号或密码错误", ex.getMessage());
        verify(userAccountMapper).incrementFailedCount(eq("uid-1"), eq(5), any(LocalDateTime.class), any(LocalDateTime.class));
    }

    @Test
    @DisplayName("锁定期内拒绝登录（即使密码正确）")
    void shouldRejectLockedAccount() {
        UserAccountEntity account = account();
        account.setLockedUntil(LocalDateTime.now().plusMinutes(5));
        when(userAccountMapper.selectOne(any())).thenReturn(account);

        BizException ex = assertThrows(BizException.class, () -> authService.login(dto("zhangsan", "Abcd1234@")));

        assertEquals("账号已锁定，请稍后重试", ex.getMessage());
        verify(userAccountMapper, never()).incrementFailedCount(any(), anyInt(), any(), any());
    }

    @Test
    @DisplayName("停用账号拒绝登录")
    void shouldRejectDisabledAccount() {
        UserAccountEntity account = account();
        account.setStatus(0);
        when(userAccountMapper.selectOne(any())).thenReturn(account);

        BizException ex = assertThrows(BizException.class, () -> authService.login(dto("zhangsan", "Abcd1234@")));

        assertEquals("账号已停用，请联系管理员", ex.getMessage());
    }

    @Test
    @DisplayName("绑定人员已离场拒绝登录")
    void shouldRejectInactivePerson() {
        UserAccountEntity account = account();
        account.setPersonId("p1");
        PersonVO person = new PersonVO();
        person.setPersonId("p1");
        person.setStatus(2);
        when(userAccountMapper.selectOne(any())).thenReturn(account);
        when(personQueryService.getById("p1")).thenReturn(person);

        BizException ex = assertThrows(BizException.class, () -> authService.login(dto("zhangsan", "Abcd1234@")));

        assertEquals(ErrorCode.LOGIN_FAILED.getCode(), ex.getCode());
        assertTrue(ex.getMessage().contains("人员已离场或请假"));
        verify(jwtTokenProvider, never()).createToken(any(), any());
    }

    @Test
    @DisplayName("账号没有启用角色时拒绝登录")
    void shouldRejectAccountWithoutEnabledRole() {
        UserAccountEntity account = account();
        AuthUser user = signedInUser();
        user.setRoles(new java.util.ArrayList<>());
        when(userAccountMapper.selectOne(any())).thenReturn(account);
        when(snapshotLoader.buildAuthUser(account, null)).thenReturn(user);

        BizException ex = assertThrows(BizException.class, () -> authService.login(dto("zhangsan", "Abcd1234@")));

        assertEquals("账号未分配可用角色，请联系管理员", ex.getMessage());
    }

    @Test
    @DisplayName("/auth/me 返回当前上下文身份，不含令牌")
    void shouldReturnCurrentUser() {
        AuthUser user = signedInUser();
        user.setPermissions(new java.util.LinkedHashSet<>(java.util.Arrays.asList("task:view")));
        AuthContext.set(user);

        LoginVO vo = authService.me();

        assertEquals("uid-1", vo.getUserId());
        assertEquals("zhangsan", vo.getUsername());
        assertEquals("OWN", vo.getDataScope());
        assertNull(vo.getToken());
        assertNull(vo.getExpiresAt());
        assertEquals(1, vo.getPermissions().size());
    }

    @Test
    @DisplayName("修改密码成功：更新哈希、强制改密清零、令牌版本 +1")
    void shouldChangePassword() {
        AuthUser user = signedInUser();
        AuthContext.set(user);
        UserAccountEntity account = account();
        account.setMustChangePwd(1);
        when(userAccountMapper.selectById("uid-1")).thenReturn(account);
        PasswordChangeDTO dto = new PasswordChangeDTO();
        dto.setOldPassword("Abcd1234@");
        dto.setNewPassword("NewPass5678@");

        authService.changePassword(dto);

        ArgumentCaptor<UserAccountEntity> captor = ArgumentCaptor.forClass(UserAccountEntity.class);
        verify(userAccountMapper).updateById(captor.capture());
        UserAccountEntity update = captor.getValue();
        assertEquals("uid-1", update.getId());
        assertTrue(PasswordHasher.matches("NewPass5678@", update.getPasswordHash()));
        assertEquals(Integer.valueOf(0), update.getMustChangePwd());
        assertEquals(Integer.valueOf(3), update.getTokenVersion());
        assertNotNull(update.getPwdUpdatedAt());
    }

    @Test
    @DisplayName("原密码错误返回 1010；新密码不合规或与原密码相同返回 1001")
    void shouldRejectBadPasswordChange() {
        AuthContext.set(signedInUser());
        when(userAccountMapper.selectById("uid-1")).thenReturn(account());

        PasswordChangeDTO wrongOld = new PasswordChangeDTO();
        wrongOld.setOldPassword("Wrong1234");
        wrongOld.setNewPassword("NewPass5678@");
        assertEquals("原密码不正确",
                assertThrows(BizException.class, () -> authService.changePassword(wrongOld)).getMessage());

        PasswordChangeDTO weak = new PasswordChangeDTO();
        weak.setOldPassword("Abcd1234@");
        weak.setNewPassword("abcdefgh");
        BizException weakEx = assertThrows(BizException.class, () -> authService.changePassword(weak));
        assertEquals(ErrorCode.PARAM_INVALID.getCode(), weakEx.getCode());

        PasswordChangeDTO same = new PasswordChangeDTO();
        same.setOldPassword("Abcd1234@");
        same.setNewPassword("Abcd1234@");
        BizException sameEx = assertThrows(BizException.class, () -> authService.changePassword(same));
        assertEquals("新密码不能与原密码相同", sameEx.getMessage());
        verify(userAccountMapper, never()).updateById(any());
    }

    @Test
    @DisplayName("未登录调用 me / changePassword 返回 1009")
    void shouldRejectAnonymous() {
        assertEquals(ErrorCode.UNAUTHORIZED.getCode(),
                assertThrows(BizException.class, () -> authService.me()).getCode());
        PasswordChangeDTO dto = new PasswordChangeDTO();
        dto.setOldPassword("x");
        dto.setNewPassword("y");
        assertEquals(ErrorCode.UNAUTHORIZED.getCode(),
                assertThrows(BizException.class, () -> authService.changePassword(dto)).getCode());
        assertFalse(false);
    }
}
