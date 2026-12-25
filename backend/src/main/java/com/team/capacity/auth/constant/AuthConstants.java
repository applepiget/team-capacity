package com.team.capacity.auth.constant;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

/**
 * 认证相关常量。
 */
public final class AuthConstants {

    /** 令牌请求头，与接口契约一致，不加 Bearer 前缀 */
    public static final String TOKEN_HEADER = "token";

    /** 令牌 claim：账号 ID */
    public static final String CLAIM_USER_ID = "userId";

    /** 令牌 claim：令牌版本（账号改密、重置、停用时 +1，旧令牌作废） */
    public static final String CLAIM_TOKEN_VERSION = "ver";

    /**
     * 免鉴权白名单，必须逐条注释原因。
     * auth/login：无令牌才能取令牌，纳入鉴权会形成死锁；
     * health：部署脚本 / 监控探针无凭据健康检查，仅执行 SELECT 1，不暴露业务数据；
     * 原 person/list 已移出（登录页不再需要成员下拉）。
     */
    public static final Set<String> WHITE_LIST = Collections.unmodifiableSet(new HashSet<>(Arrays.asList(
            "/udp-aplt/team/auth/login",
            "/udp-aplt/team/health"
    )));

    /**
     * 强制改密状态下仍允许访问的接口（登录即可），其余接口一律 1010。
     */
    public static final Set<String> PWD_CHANGE_ALLOWED = Collections.unmodifiableSet(new HashSet<>(Arrays.asList(
            "/udp-aplt/team/auth/me",
            "/udp-aplt/team/auth/changePassword",
            "/udp-aplt/team/auth/logout"
    )));

    private AuthConstants() {
    }
}
