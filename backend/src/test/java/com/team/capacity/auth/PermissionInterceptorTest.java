package com.team.capacity.auth;

import com.team.capacity.auth.annotation.RequirePermission;
import com.team.capacity.auth.constant.PermissionCodes;
import com.team.capacity.auth.context.AuthContext;
import com.team.capacity.auth.interceptor.PermissionInterceptor;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.method.HandlerMethod;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 权限拦截器单测：@RequirePermission 任一满足、auth:login 放行、未登录 1009、越权 1003。
 */
@DisplayName("M-05 权限拦截器")
class PermissionInterceptorTest {

    private final PermissionInterceptor interceptor = new PermissionInterceptor();

    @BeforeAll
    static void init() {
        AuthTestSupport.initEntityCaches();
    }

    @AfterEach
    void clear() {
        AuthContext.clear();
    }

    /** 测试用控制器：覆盖单权限、多权限任一、登录即可、无注解四种形态 */
    static class SampleController {

        @RequirePermission(PermissionCodes.TASK_VIEW)
        public void view() {
        }

        @RequirePermission(PermissionCodes.LOGIN)
        public void loginOnly() {
        }

        @RequirePermission({PermissionCodes.TASK_UPDATE, PermissionCodes.TASK_DELETE})
        public void anyOf() {
        }

        public void noAnnotation() {
        }
    }

    private HandlerMethod handler(String methodName) throws Exception {
        return new HandlerMethod(new SampleController(), SampleController.class.getMethod(methodName));
    }

    @Test
    @DisplayName("未登录调用需权限接口返回 1009")
    void shouldRejectAnonymous() throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();

        boolean pass = interceptor.preHandle(new MockHttpServletRequest(), response, handler("view"));

        assertFalse(pass);
        assertTrue(response.getContentAsString().contains("\"code\":1009"), response.getContentAsString());
    }

    @Test
    @DisplayName("auth:login 注解登录即可放行")
    void shouldPassLoginOnly() throws Exception {
        AuthContext.set(AuthTestSupport.ownScopeMember("p1"));
        MockHttpServletResponse response = new MockHttpServletResponse();

        assertTrue(interceptor.preHandle(new MockHttpServletRequest(), response, handler("loginOnly")));
    }

    @Test
    @DisplayName("拥有所需权限点放行")
    void shouldPassWithPermission() throws Exception {
        AuthContext.set(AuthTestSupport.ownScopeMember("p1", PermissionCodes.TASK_VIEW));

        assertTrue(interceptor.preHandle(new MockHttpServletRequest(), new MockHttpServletResponse(), handler("view")));
    }

    @Test
    @DisplayName("缺少所需权限点返回 1003")
    void shouldRejectWithoutPermission() throws Exception {
        AuthContext.set(AuthTestSupport.ownScopeMember("p1", PermissionCodes.TASK_CREATE));
        MockHttpServletResponse response = new MockHttpServletResponse();

        boolean pass = interceptor.preHandle(new MockHttpServletRequest(), response, handler("view"));

        assertFalse(pass);
        assertTrue(response.getContentAsString().contains("\"code\":1003"), response.getContentAsString());
    }

    @Test
    @DisplayName("多权限点满足其一即可")
    void shouldPassWhenAnyPermissionMatches() throws Exception {
        AuthContext.set(AuthTestSupport.ownScopeMember("p1", PermissionCodes.TASK_DELETE));

        assertTrue(interceptor.preHandle(new MockHttpServletRequest(), new MockHttpServletResponse(), handler("anyOf")));
    }

    @Test
    @DisplayName("方法未标注权限点时默认放行（架构测试兜底必须标注）")
    void shouldPassUnannotated() throws Exception {
        assertTrue(interceptor.preHandle(new MockHttpServletRequest(), new MockHttpServletResponse(),
                handler("noAnnotation")));
    }

    @Test
    @DisplayName("非 HandlerMethod 处理器直接放行")
    void shouldPassNonHandlerMethod() {
        assertTrue(interceptor.preHandle(new MockHttpServletRequest(), new MockHttpServletResponse(), new Object()));
    }
}
