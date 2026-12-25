package com.team.capacity.auth;

import com.team.capacity.auth.annotation.RequirePermission;
import com.team.capacity.auth.controller.AuthController;
import com.team.capacity.common.health.HealthController;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.core.type.filter.AnnotationTypeFilter;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 架构扫描：所有 Controller 接口方法必须标注 @RequirePermission（类级或方法级）。
 *
 * <p>防漏标：未标注的接口会被 PermissionInterceptor 默认放行，新接口一旦忘记标注就等于对所有登录账号开放。
 * 白名单仅 auth/login 与 health（均免鉴权，无需 @RequirePermission）。</p>
 */
@DisplayName("M-05 Controller 权限注解扫描")
class ControllerPermissionAnnotationTest {

    @Test
    @DisplayName("所有 Controller 的映射方法均标注 @RequirePermission（白名单仅 auth/login 与 health）")
    void everyHandlerShouldDeclarePermission() throws Exception {
        ClassPathScanningCandidateComponentProvider scanner = new ClassPathScanningCandidateComponentProvider(false);
        scanner.addIncludeFilter(new AnnotationTypeFilter(RestController.class));
        Set<BeanDefinition> candidates = scanner.findCandidateComponents("com.team.capacity");

        List<String> missing = new ArrayList<>();
        int checked = 0;
        for (BeanDefinition candidate : candidates) {
            Class<?> clazz = Class.forName(candidate.getBeanClassName());
            boolean classAnnotated = clazz.isAnnotationPresent(RequirePermission.class);
            for (Method method : clazz.getDeclaredMethods()) {
                if (!AnnotatedElementUtils.hasAnnotation(method, RequestMapping.class)) {
                    continue;
                }
                if (clazz == AuthController.class && "login".equals(method.getName())) {
                    continue;
                }
                if (clazz == HealthController.class && "health".equals(method.getName())) {
                    continue;
                }
                checked++;
                if (!classAnnotated && !method.isAnnotationPresent(RequirePermission.class)) {
                    missing.add(clazz.getSimpleName() + "#" + method.getName());
                }
            }
        }
        assertTrue(candidates.size() >= 7, "应扫描到至少 7 个控制器，实际 " + candidates.size());
        assertTrue(checked >= 30, "应检查到至少 30 个接口方法，实际 " + checked);
        assertTrue(missing.isEmpty(), "以下接口缺少 @RequirePermission：" + missing);
    }
}
