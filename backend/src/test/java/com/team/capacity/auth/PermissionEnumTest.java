package com.team.capacity.auth;

import com.team.capacity.auth.constant.PermissionCodes;
import com.team.capacity.auth.enums.PermissionEnum;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 权限点枚举契约：23 个可配置 + 1 个虚拟登录权限点。
 */
@DisplayName("M-05 权限点枚举")
class PermissionEnumTest {

    @Test
    @DisplayName("可配置权限点共 23 个且编码唯一，虚拟 auth:login 不计入")
    void shouldHave19ConfigurableUniqueCodes() {
        List<PermissionEnum> list = PermissionEnum.configurableList();
        Set<String> codes = new HashSet<>();
        for (PermissionEnum item : list) {
            assertTrue(codes.add(item.getPermCode()), "权限点编码重复：" + item.getPermCode());
            assertTrue(item.isConfigurable());
            assertFalse(PermissionCodes.LOGIN.equals(item.getPermCode()));
        }
        assertEquals(23, list.size());
        assertEquals(24, PermissionEnum.values().length);
    }

    @Test
    @DisplayName("configurableCodes 有序且不含 auth:login；LOGIN/isConfigurable 判定正确")
    void shouldExposeOrderedConfigurableCodes() {
        Set<String> codes = PermissionEnum.configurableCodes();

        assertEquals(23, codes.size());
        assertFalse(codes.contains(PermissionCodes.LOGIN));
        assertTrue(codes.contains(PermissionCodes.TASK_VIEW));
        assertTrue(codes.contains(PermissionCodes.ROLE_MANAGE));
        assertTrue(PermissionEnum.isConfigurable(PermissionCodes.ACCOUNT_MANAGE));
        assertFalse(PermissionEnum.isConfigurable(PermissionCodes.LOGIN));
        assertFalse(PermissionEnum.isConfigurable("not:exists"));
        assertFalse(PermissionEnum.isConfigurable(null));
    }
}
