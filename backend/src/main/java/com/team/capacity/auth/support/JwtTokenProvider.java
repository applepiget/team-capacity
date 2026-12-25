package com.team.capacity.auth.support;

import cn.hutool.core.util.StrUtil;
import com.auth0.jwt.JWT;
import com.auth0.jwt.JWTVerifier;
import com.auth0.jwt.algorithms.Algorithm;
import com.auth0.jwt.exceptions.JWTVerificationException;
import com.auth0.jwt.exceptions.TokenExpiredException;
import com.auth0.jwt.interfaces.DecodedJWT;
import com.team.capacity.auth.config.TeamAuthProperties;
import com.team.capacity.auth.constant.AuthConstants;
import com.team.capacity.common.exception.BizException;
import com.team.capacity.common.exception.ErrorCode;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Date;

/**
 * 令牌签发与解析：HS256，带有效期（默认 12 小时）与令牌版本 {@code ver}。
 *
 * <p>令牌只携带 {@code userId} / {@code ver} / {@code iat} / {@code exp}，不放角色与人员：
 * 角色与权限每次请求按库加载，保证角色调整、停用即时生效。</p>
 */
@Component
public class JwtTokenProvider {

    /** 验签器，密钥唯一来源为 TeamAuthProperties */
    private final JWTVerifier verifier;

    private final Algorithm algorithm;

    /** 令牌有效期（小时） */
    private final int expireHours;

    public JwtTokenProvider(TeamAuthProperties properties) {
        String secret = StrUtil.trim(properties.getSecret());
        if (StrUtil.isBlank(secret)) {
            throw new IllegalStateException("TEAM_JWT_SECRET 未配置，拒绝初始化令牌组件");
        }
        this.algorithm = Algorithm.HMAC256(secret);
        this.verifier = JWT.require(algorithm).build();
        this.expireHours = properties.getExpireHours() == null || properties.getExpireHours() < 1
                ? TeamAuthProperties.DEFAULT_EXPIRE_HOURS : properties.getExpireHours();
    }

    /**
     * 签发令牌。
     *
     * @param userId       账号 ID
     * @param tokenVersion 账号当前令牌版本
     * @return JWT 字符串
     */
    public String createToken(String userId, Integer tokenVersion) {
        LocalDateTime now = LocalDateTime.now();
        return JWT.create()
                .withClaim(AuthConstants.CLAIM_USER_ID, userId)
                .withClaim(AuthConstants.CLAIM_TOKEN_VERSION, tokenVersion == null ? 0 : tokenVersion)
                .withIssuedAt(toDate(now))
                .withExpiresAt(toDate(now.plusHours(expireHours)))
                .sign(algorithm);
    }

    /**
     * 计算签发时刻对应的过期时间。
     *
     * @param issuedAt 签发时刻
     * @return 过期时刻
     */
    public LocalDateTime expiresAt(LocalDateTime issuedAt) {
        return issuedAt.plusHours(expireHours);
    }

    public int getExpireHours() {
        return expireHours;
    }

    /**
     * 验签并解析令牌负载；过期与非法一律抛 1009。
     *
     * @param token JWT 字符串
     * @return 令牌负载（userId + ver）
     */
    public TokenPayload parse(String token) {
        DecodedJWT decoded;
        try {
            decoded = verifier.verify(token);
        } catch (TokenExpiredException e) {
            throw new BizException(ErrorCode.UNAUTHORIZED, "登录已过期，请重新登录");
        } catch (JWTVerificationException e) {
            throw new BizException(ErrorCode.UNAUTHORIZED, "登录凭证无效，请重新登录");
        }
        String userId = decoded.getClaim(AuthConstants.CLAIM_USER_ID).asString();
        Integer tokenVersion = decoded.getClaim(AuthConstants.CLAIM_TOKEN_VERSION).asInt();
        if (StrUtil.isBlank(userId) || tokenVersion == null) {
            throw new BizException(ErrorCode.UNAUTHORIZED, "登录凭证缺少必要信息，请重新登录");
        }
        return new TokenPayload(userId, tokenVersion);
    }

    private static Date toDate(LocalDateTime time) {
        return Date.from(time.atZone(ZoneId.systemDefault()).toInstant());
    }

    /**
     * 令牌负载：只含账号 ID 与令牌版本，其余身份数据每次请求按库加载。
     */
    public static final class TokenPayload {

        private final String userId;

        private final int tokenVersion;

        public TokenPayload(String userId, int tokenVersion) {
            this.userId = userId;
            this.tokenVersion = tokenVersion;
        }

        public String getUserId() {
            return userId;
        }

        public int getTokenVersion() {
            return tokenVersion;
        }
    }
}
