package com.team.capacity.auth.interceptor;

import com.team.capacity.auth.annotation.RequirePermission;
import com.team.capacity.auth.constant.PermissionCodes;
import com.team.capacity.auth.context.AuthContext;
import com.team.capacity.auth.context.AuthUser;
import com.team.capacity.auth.support.AuthResponseWriter;
import com.team.capacity.common.exception.ErrorCode;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.util.Arrays;

/**
 * 授权拦截器（order=20）：校验 {@link RequirePermission}，失败输出 1003。
 *
 * <p>{@code value} 为权限点编码数组（满足其一即可）；含 {@code auth:login} 直接放行。
 * 未标注的方法默认放行（由架构测试保证所有业务方法均标注）。</p>
 */
@Slf4j
@Component
public class PermissionInterceptor implements HandlerInterceptor {

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if (!(handler instanceof HandlerMethod)) {
            return true;
        }
        HandlerMethod handlerMethod = (HandlerMethod) handler;
        RequirePermission requirement = handlerMethod.getMethodAnnotation(RequirePermission.class);
        if (requirement == null) {
            requirement = handlerMethod.getBeanType().getAnnotation(RequirePermission.class);
        }
        if (requirement == null) {
            return true;
        }
        AuthUser user = AuthContext.get();
        if (user == null) {
            return AuthResponseWriter.write(response, ErrorCode.UNAUTHORIZED.getCode(), "缺少登录凭证，请先登录");
        }
        String[] required = requirement.value();
        if (required != null) {
            for (String code : required) {
                if (PermissionCodes.LOGIN.equals(code)) {
                    return true;
                }
            }
            if (user.hasAnyPermission(required)) {
                return true;
            }
        }
        log.warn("越权访问被拦截，uri={}, userId={}, required={}",
                request.getRequestURI(), user.getUserId(), Arrays.toString(required));
        return AuthResponseWriter.write(response, ErrorCode.NO_PERMISSION.getCode(), "当前账号无权限");
    }
}
