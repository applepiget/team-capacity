package com.team.capacity.auth.annotation;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 权限点要求注解：标注在 Controller 方法或类上，由 PermissionInterceptor 统一校验。
 *
 * <p>{@code value} 为权限点编码数组，满足其一即可；{@code auth:login} 表示登录即可。
 * 所有 Controller 业务方法必须标注（或类上标注），由架构测试扫描兜底。</p>
 */
@Target({ElementType.METHOD, ElementType.TYPE})
@Retention(RetentionPolicy.RUNTIME)
public @interface RequirePermission {

    /**
     * 所需权限点编码集合，满足其一即可。
     *
     * @return 权限点编码数组
     */
    String[] value();
}
