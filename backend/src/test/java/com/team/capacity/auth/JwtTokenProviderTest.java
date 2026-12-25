package com.team.capacity.auth;

import com.auth0.jwt.JWT;
import com.auth0.jwt.algorithms.Algorithm;
import com.auth0.jwt.interfaces.DecodedJWT;
import com.team.capacity.auth.config.TeamAuthProperties;
import com.team.capacity.auth.support.JwtTokenProvider;
import com.team.capacity.common.exception.BizException;
import com.team.capacity.common.exception.ErrorCode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.Date;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 令牌组件单测：带有效期与令牌版本，只携带 userId / ver，不携带角色与人员。
 */
@DisplayName("M-05 令牌签发与验签")
class JwtTokenProviderTest {

    private final JwtTokenProvider provider = new JwtTokenProvider(AuthTestSupport.validProperties());

    @Test
    @DisplayName("签发后可解析出账号 ID 与令牌版本")
    void shouldRoundTripUserIdAndVersion() {
        String token = provider.createToken("2133759104668274688", 3);

        JwtTokenProvider.TokenPayload payload = provider.parse(token);

        assertEquals("2133759104668274688", payload.getUserId());
        assertEquals(3, payload.getTokenVersion());
    }

    @Test
    @DisplayName("令牌携带 exp 与 iat，默认有效期为 12 小时")
    void shouldCarryExpiration() {
        LocalDateTime before = LocalDateTime.now();
        String token = provider.createToken("u1", 0);
        DecodedJWT decoded = JWT.decode(token);

        assertNotNull(decoded.getExpiresAt(), "必须携带 exp");
        assertNotNull(decoded.getIssuedAt(), "必须携带 iat");
        long hours = (decoded.getExpiresAt().getTime() - decoded.getIssuedAt().getTime()) / 3600000L;
        assertEquals(12L, hours);
        assertEquals(12, provider.getExpireHours());
        assertTrue(provider.expiresAt(before).isAfter(before));
    }

    @Test
    @DisplayName("roles / personId 不进令牌（每次请求按库加载），令牌不含旧 claim")
    void shouldNotCarryRoleOrPersonClaims() {
        String token = provider.createToken("u1", 0);
        DecodedJWT decoded = JWT.decode(token);

        assertEquals(null, decoded.getClaim("role").asString());
        assertEquals(null, decoded.getClaim("personId").asString());
        assertNotNull(provider.parse(token));
    }

    @Test
    @DisplayName("过期令牌返回 1009「登录已过期，请重新登录」")
    void shouldRejectExpiredToken() {
        String expired = JWT.create()
                .withClaim("userId", "u1")
                .withClaim("ver", 0)
                .withExpiresAt(new Date(System.currentTimeMillis() - 60_000))
                .sign(Algorithm.HMAC256(AuthTestSupport.VALID_SECRET));

        BizException ex = assertThrows(BizException.class, () -> provider.parse(expired));

        assertEquals(ErrorCode.UNAUTHORIZED.getCode(), ex.getCode());
        assertEquals("登录已过期，请重新登录", ex.getMessage());
    }

    @Test
    @DisplayName("签名被篡改返回 1009")
    void shouldRejectTamperedToken() {
        String token = provider.createToken("u1", 0) + "x";

        BizException ex = assertThrows(BizException.class, () -> provider.parse(token));

        assertEquals(ErrorCode.UNAUTHORIZED.getCode(), ex.getCode());
    }

    @Test
    @DisplayName("其他密钥签发的令牌返回 1009")
    void shouldRejectTokenFromAnotherSecret() {
        TeamAuthProperties other = AuthTestSupport.validProperties();
        other.setSecret("another-secret-key-for-team-capacity-99999");
        String foreign = new JwtTokenProvider(other).createToken("u1", 0);

        BizException ex = assertThrows(BizException.class, () -> provider.parse(foreign));

        assertEquals(ErrorCode.UNAUTHORIZED.getCode(), ex.getCode());
    }

    @Test
    @DisplayName("缺少 userId 或 ver 的令牌返回 1009")
    void shouldRejectTokenWithoutRequiredClaims() {
        String noUser = JWT.create()
                .withClaim("ver", 0)
                .withExpiresAt(new Date(System.currentTimeMillis() + 60_000))
                .sign(Algorithm.HMAC256(AuthTestSupport.VALID_SECRET));
        String noVer = JWT.create()
                .withClaim("userId", "u1")
                .withExpiresAt(new Date(System.currentTimeMillis() + 60_000))
                .sign(Algorithm.HMAC256(AuthTestSupport.VALID_SECRET));

        assertEquals(ErrorCode.UNAUTHORIZED.getCode(),
                assertThrows(BizException.class, () -> provider.parse(noUser)).getCode());
        assertEquals(ErrorCode.UNAUTHORIZED.getCode(),
                assertThrows(BizException.class, () -> provider.parse(noVer)).getCode());
    }

    @Test
    @DisplayName("密钥缺失或过短时拒绝初始化")
    void shouldRejectBlankSecret() {
        assertThrows(IllegalStateException.class, () -> new JwtTokenProvider(new TeamAuthProperties()));
    }
}
