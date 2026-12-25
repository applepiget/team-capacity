package com.team.capacity.exchange;

import com.team.capacity.auth.annotation.RequirePermission;
import com.team.capacity.auth.constant.PermissionCodes;
import com.team.capacity.exchange.controller.ExchangeController;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;

import java.lang.reflect.Method;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 数据交换入口的路径与权限契约：只锁注解，不启动 Spring。
 *
 * <p>为什么值得为这几行注解写测试：无令牌访问任何路径都会先被鉴权拦截器挡下（返回 1009），
 * 所以 <b>curl 探活无法区分「接口存在」与「路径写错」</b>；而权限注解一旦漏标，
 * 成员就能调导入接口（R-X20 要求仅系统管理员），这类漏洞不会有任何报错提示。</p>
 */
@DisplayName("M-06 数据交换接口路径与权限契约")
class ExchangeControllerMappingTest {

    /** 四条接口的方法名 */
    private static final String[] METHODS = {"taskTemplate", "taskImport", "taskExport", "backupExport"};

    @Test
    @DisplayName("类级前缀固定为 /udp-aplt/team/exchange")
    void shouldKeepClassLevelPrefix() {
        RequestMapping mapping = ExchangeController.class.getAnnotation(RequestMapping.class);
        assertNotNull(mapping, "ExchangeController 必须有 @RequestMapping");
        assertEquals(Arrays.asList("/udp-aplt/team/exchange"), Arrays.asList(mapping.value()));
    }

    @Test
    @DisplayName("四条接口映射到契约登记的路径（API-23 ~ API-26）")
    void shouldMapAllFourPaths() {
        assertEquals("/taskTemplate", postPathOf("taskTemplate"));
        assertEquals("/taskImport", postPathOf("taskImport"));
        assertEquals("/taskExport", postPathOf("taskExport"));
        assertEquals("/backupExport", postPathOf("backupExport"));
    }

    @Test
    @DisplayName("四条接口全部标注 @RequirePermission（导入 / 导出 / 备份 各自权限点）")
    void shouldRequirePermissionOnAll() {
        assertPermission("taskTemplate", PermissionCodes.EXCHANGE_IMPORT);
        assertPermission("taskImport", PermissionCodes.EXCHANGE_IMPORT);
        assertPermission("taskExport", PermissionCodes.EXCHANGE_EXPORT);
        assertPermission("backupExport", PermissionCodes.EXCHANGE_BACKUP);
    }

    private void assertPermission(String methodName, String expectedCode) {
        Method method = find(methodName);
        RequirePermission permission = method.getAnnotation(RequirePermission.class);
        assertNotNull(permission, methodName + " 必须标注 @RequirePermission");
        assertArrayEquals(new String[]{expectedCode}, permission.value(), methodName + " 权限点不符");
    }

    @Test
    @DisplayName("四条接口全部为 POST（ADR-005）")
    void shouldBePostOnly() {
        for (String methodName : METHODS) {
            assertTrue(find(methodName).getAnnotation(PostMapping.class) != null,
                    methodName + " 必须标注 @PostMapping");
        }
    }

    private Method find(String methodName) {
        return Arrays.stream(ExchangeController.class.getDeclaredMethods())
                .filter(item -> item.getName().equals(methodName))
                .findFirst()
                .orElseThrow(() -> new AssertionError("ExchangeController 缺少方法：" + methodName));
    }

    private String postPathOf(String methodName) {
        PostMapping mapping = find(methodName).getAnnotation(PostMapping.class);
        assertNotNull(mapping, methodName + " 必须标注 @PostMapping");
        assertEquals(1, mapping.value().length, methodName + " 只应声明一个路径");
        return mapping.value()[0];
    }
}
