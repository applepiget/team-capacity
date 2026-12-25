package com.team.capacity.auth.interceptor;

import cn.hutool.core.util.StrUtil;
import com.team.capacity.auth.constant.AuthConstants;
import com.team.capacity.auth.context.AuthContext;
import com.team.capacity.auth.entity.UserAccountEntity;
import com.team.capacity.auth.mapper.UserAccountMapper;
import com.team.capacity.auth.service.AuthSnapshotLoader;
import com.team.capacity.auth.support.AuthResponseWriter;
import com.team.capacity.auth.support.JwtTokenProvider;
import com.team.capacity.common.exception.BizException;
import com.team.capacity.common.exception.ErrorCode;
import com.team.capacity.person.service.PersonQueryService;
import com.team.capacity.person.vo.PersonVO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

/**
 * 认证拦截器（order=10）：验签 → 查账号/令牌版本/人员状态 → 按库加载角色与权限 → 写入上下文。
 *
 * <p>白名单仅 {@code auth/login} 与 {@code health}；停用、改密/重置（ver 变化）人员离场一律 1009；
 * 强制改密状态下除 me/changePassword/logout 外返回 1010。</p>
 */
@Slf4j
@Component
public class AuthInterceptor implements HandlerInterceptor {

    private final JwtTokenProvider jwtTokenProvider;

    private final UserAccountMapper userAccountMapper;

    private final PersonQueryService personQueryService;

    private final AuthSnapshotLoader snapshotLoader;

    public AuthInterceptor(JwtTokenProvider jwtTokenProvider, UserAccountMapper userAccountMapper,
                           PersonQueryService personQueryService, AuthSnapshotLoader snapshotLoader) {
        this.jwtTokenProvider = jwtTokenProvider;
        this.userAccountMapper = userAccountMapper;
        this.personQueryService = personQueryService;
        this.snapshotLoader = snapshotLoader;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
            return true;
        }
        String uri = request.getRequestURI();
        if (AuthConstants.WHITE_LIST.contains(uri)) {
            return true;
        }
        String token = request.getHeader(AuthConstants.TOKEN_HEADER);
        if (StrUtil.isBlank(token)) {
            log.warn("缺少登录凭证，uri={}", uri);
            return AuthResponseWriter.write(response, ErrorCode.UNAUTHORIZED.getCode(), "缺少登录凭证，请先登录");
        }
        try {
            JwtTokenProvider.TokenPayload payload = jwtTokenProvider.parse(token);
            UserAccountEntity account = userAccountMapper.selectById(payload.getUserId());
            if (account == null || !Integer.valueOf(1).equals(account.getStatus())) {
                throw new BizException(ErrorCode.UNAUTHORIZED, "登录态已失效，请重新登录");
            }
            int currentVersion = account.getTokenVersion() == null ? 0 : account.getTokenVersion();
            if (currentVersion != payload.getTokenVersion()) {
                throw new BizException(ErrorCode.UNAUTHORIZED, "登录态已失效，请重新登录");
            }
            String personName = null;
            if (StrUtil.isNotBlank(account.getPersonId())) {
                PersonVO person = personQueryService.getById(account.getPersonId());
                if (person == null || !Integer.valueOf(1).equals(person.getStatus())) {
                    throw new BizException(ErrorCode.UNAUTHORIZED, "账号对应人员已离场或请假，请重新登录");
                }
                personName = person.getPersonName();
            }
            if (Integer.valueOf(1).equals(account.getMustChangePwd())
                    && !AuthConstants.PWD_CHANGE_ALLOWED.contains(uri)) {
                throw new BizException(ErrorCode.LOGIN_FAILED, "首次登录请先修改密码");
            }
            AuthContext.set(snapshotLoader.buildAuthUser(account, personName));
            return true;
        } catch (BizException e) {
            log.warn("认证失败，uri={}, code={}, msg={}", uri, e.getCode(), e.getMessage());
            return AuthResponseWriter.write(response, e.getCode(), e.getMessage());
        }
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler, Exception ex) {
        // 线程池复用场景必须清理，避免身份串到下一个请求
        AuthContext.clear();
    }
}
