package com.team.capacity.auth;

import com.team.capacity.auth.context.AuthContext;
import com.team.capacity.auth.context.AuthUser;
import com.team.capacity.auth.entity.UserAccountEntity;
import com.team.capacity.auth.interceptor.AuthInterceptor;
import com.team.capacity.auth.mapper.UserAccountMapper;
import com.team.capacity.auth.service.AuthSnapshotLoader;
import com.team.capacity.auth.support.JwtTokenProvider;
import com.team.capacity.common.exception.BizException;
import com.team.capacity.common.exception.ErrorCode;
import com.team.capacity.person.service.PersonQueryService;
import com.team.capacity.person.vo.PersonVO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 认证拦截器单测：白名单、令牌、账号状态、令牌版本、人员状态、强制改密拦截与上下文清理。
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("M-05 认证拦截器")
class AuthInterceptorTest {

    @Mock
    private JwtTokenProvider jwtTokenProvider;

    @Mock
    private UserAccountMapper userAccountMapper;

    @Mock
    private PersonQueryService personQueryService;

    @Mock
    private AuthSnapshotLoader snapshotLoader;

    @InjectMocks
    private AuthInterceptor interceptor;

    @BeforeEach
    void setUp() {
        AuthTestSupport.initEntityCaches();
    }

    @AfterEach
    void tearDown() {
        AuthContext.clear();
    }

    private MockHttpServletRequest request(String uri, String token) {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", uri);
        if (token != null) {
            request.addHeader("token", token);
        }
        return request;
    }

    private UserAccountEntity account() {
        UserAccountEntity account = new UserAccountEntity();
        account.setId("uid-1");
        account.setUsername("zhangsan");
        account.setStatus(1);
        account.setTokenVersion(2);
        account.setMustChangePwd(0);
        return account;
    }

    @Test
    @DisplayName("白名单 auth/login 与 health 直接放行，不解析令牌")
    void shouldPassWhitelist() throws Exception {
        boolean loginPass = interceptor.preHandle(request("/udp-aplt/team/auth/login", null),
                new MockHttpServletResponse(), new Object());
        boolean healthPass = interceptor.preHandle(request("/udp-aplt/team/health", null),
                new MockHttpServletResponse(), new Object());

        assertTrue(loginPass);
        assertTrue(healthPass);
        verify(jwtTokenProvider, never()).parse(anyString());
    }

    @Test
    @DisplayName("缺少令牌返回 1009")
    void shouldRejectMissingToken() throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();

        boolean pass = interceptor.preHandle(request("/udp-aplt/team/task/list", null), response, new Object());

        assertFalse(pass);
        assertTrue(response.getContentAsString().contains("\"code\":1009"));
    }

    @Test
    @DisplayName("令牌解析失败（过期/非法）返回 1009")
    void shouldRejectInvalidToken() throws Exception {
        when(jwtTokenProvider.parse("bad")).thenThrow(new BizException(ErrorCode.UNAUTHORIZED, "登录已过期，请重新登录"));
        MockHttpServletResponse response = new MockHttpServletResponse();

        boolean pass = interceptor.preHandle(request("/udp-aplt/team/task/list", "bad"), response, new Object());

        assertFalse(pass);
        assertTrue(response.getContentAsString().contains("登录已过期"));
    }

    @Test
    @DisplayName("账号不存在或已停用返回 1009")
    void shouldRejectDisabledOrMissingAccount() throws Exception {
        when(jwtTokenProvider.parse("t")).thenReturn(new JwtTokenProvider.TokenPayload("uid-1", 2));
        when(userAccountMapper.selectById("uid-1")).thenReturn(null);
        MockHttpServletResponse response = new MockHttpServletResponse();

        assertFalse(interceptor.preHandle(request("/udp-aplt/team/task/list", "t"), response, new Object()));
        assertTrue(response.getContentAsString().contains("\"code\":1009"));

        UserAccountEntity disabled = account();
        disabled.setStatus(0);
        when(userAccountMapper.selectById("uid-1")).thenReturn(disabled);
        MockHttpServletResponse second = new MockHttpServletResponse();

        assertFalse(interceptor.preHandle(request("/udp-aplt/team/task/list", "t"), second, new Object()));
        assertTrue(second.getContentAsString().contains("\"code\":1009"));
    }

    @Test
    @DisplayName("令牌版本不一致（改密/重置后旧令牌）返回 1009")
    void shouldRejectVersionMismatch() throws Exception {
        when(jwtTokenProvider.parse("t")).thenReturn(new JwtTokenProvider.TokenPayload("uid-1", 1));
        when(userAccountMapper.selectById("uid-1")).thenReturn(account());
        MockHttpServletResponse response = new MockHttpServletResponse();

        assertFalse(interceptor.preHandle(request("/udp-aplt/team/task/list", "t"), response, new Object()));
        assertTrue(response.getContentAsString().contains("\"code\":1009"));
        verify(snapshotLoader, never()).buildAuthUser(any(), any());
    }

    @Test
    @DisplayName("绑定人员已离场返回 1009")
    void shouldRejectInactivePerson() throws Exception {
        UserAccountEntity account = account();
        account.setPersonId("p1");
        PersonVO person = new PersonVO();
        person.setPersonId("p1");
        person.setStatus(2);
        when(jwtTokenProvider.parse("t")).thenReturn(new JwtTokenProvider.TokenPayload("uid-1", 2));
        when(userAccountMapper.selectById("uid-1")).thenReturn(account);
        when(personQueryService.getById("p1")).thenReturn(person);
        MockHttpServletResponse response = new MockHttpServletResponse();

        assertFalse(interceptor.preHandle(request("/udp-aplt/team/task/list", "t"), response, new Object()));
        assertTrue(response.getContentAsString().contains("人员"));
    }

    @Test
    @DisplayName("强制改密时业务接口返回 1010，me/changePassword 放行")
    void shouldBlockMustChangePassword() throws Exception {
        UserAccountEntity account = account();
        account.setMustChangePwd(1);
        AuthUser user = AuthTestSupport.ownScopeMember("p1");
        when(jwtTokenProvider.parse("t")).thenReturn(new JwtTokenProvider.TokenPayload("uid-1", 2));
        when(userAccountMapper.selectById("uid-1")).thenReturn(account);
        when(snapshotLoader.buildAuthUser(account, null)).thenReturn(user);

        MockHttpServletResponse blocked = new MockHttpServletResponse();
        assertFalse(interceptor.preHandle(request("/udp-aplt/team/task/list", "t"), blocked, new Object()));
        assertTrue(blocked.getContentAsString().contains("\"code\":1010"));

        assertTrue(interceptor.preHandle(request("/udp-aplt/team/auth/me", "t"), new MockHttpServletResponse(), new Object()));
        assertSame(user, AuthContext.get());
    }

    @Test
    @DisplayName("校验通过写入上下文，afterCompletion 清理")
    void shouldSetContextAndClear() throws Exception {
        UserAccountEntity account = account();
        account.setPersonId("p1");
        PersonVO person = new PersonVO();
        person.setPersonId("p1");
        person.setPersonName("张三");
        person.setStatus(1);
        AuthUser user = AuthTestSupport.ownScopeMember("p1", "task:view");
        when(jwtTokenProvider.parse("t")).thenReturn(new JwtTokenProvider.TokenPayload("uid-1", 2));
        when(userAccountMapper.selectById("uid-1")).thenReturn(account);
        when(personQueryService.getById("p1")).thenReturn(person);
        when(snapshotLoader.buildAuthUser(account, "张三")).thenReturn(user);

        assertTrue(interceptor.preHandle(request("/udp-aplt/team/task/list", "t"), new MockHttpServletResponse(), new Object()));
        assertNotNull(AuthContext.get());
        assertEquals("uid-p1", AuthContext.currentUserId(), "currentUserId 取 AuthUser.userId（由快照加载器填充）");

        interceptor.afterCompletion(request("/udp-aplt/team/task/list", "t"), new MockHttpServletResponse(), new Object(), null);
        assertNull(AuthContext.get());
    }
}
