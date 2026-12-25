package com.team.capacity.auth.context;

/**
 * 登录上下文：线程内传递当前请求身份，请求结束必须清理，防止线程池复用污染。
 */
public final class AuthContext {

    /** 未登录时审计字段的兜底值（仅系统任务使用） */
    private static final String SYSTEM_USER = "system";

    private static final ThreadLocal<AuthUser> HOLDER = new ThreadLocal<>();

    private AuthContext() {
    }

    /**
     * 写入当前请求身份。
     *
     * @param user 登录身份
     */
    public static void set(AuthUser user) {
        HOLDER.set(user);
    }

    /**
     * 取当前请求身份。
     *
     * @return 未登录返回 null
     */
    public static AuthUser get() {
        return HOLDER.get();
    }

    /**
     * 取当前操作者标识，供审计字段使用。
     *
     * @return 未登录返回 system
     */
    public static String currentUserId() {
        AuthUser user = HOLDER.get();
        return user == null ? SYSTEM_USER : user.getUserId();
    }

    /**
     * 清理上下文，必须在请求结束时调用。
     */
    public static void clear() {
        HOLDER.remove();
    }
}
