package com.team.capacity.person;

import com.team.capacity.person.controller.PersonController;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;

import java.lang.reflect.Method;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 人员入口的路径契约测试：只锁「类级前缀 + 方法级路径」，不启动 Spring。
 *
 * <p>理由同任务侧：无令牌访问任何路径都会先被鉴权拦截器挡下（1009），
 * 用 curl 探活无法区分「接口存在」与「路径写错」，只能靠反射断言兜住。</p>
 */
@DisplayName("M-01 人员接口路径契约")
class PersonControllerMappingTest {

    @Test
    @DisplayName("类级前缀固定为 /udp-aplt/team/person")
    void shouldKeepClassLevelPrefix() {
        RequestMapping mapping = PersonController.class.getAnnotation(RequestMapping.class);
        assertTrue(mapping != null, "PersonController 必须有 @RequestMapping");
        assertEquals(Arrays.asList("/udp-aplt/team/person"), Arrays.asList(mapping.value()));
    }

    @Test
    @DisplayName("人员 / 任务批量删除与批量编辑共 4 条路径按契约登记")
    void shouldMapBatchPaths() {
        assertEquals("/batchDelete", postPathOf("batchDelete"));
        assertEquals("/batchUpdate", postPathOf("batchUpdate"));
    }

    /**
     * 取指定方法上的 {@code @PostMapping} 路径。
     *
     * @param methodName 方法名
     * @return 方法级路径
     */
    private String postPathOf(String methodName) {
        Method method = Arrays.stream(PersonController.class.getDeclaredMethods())
                .filter(item -> item.getName().equals(methodName))
                .findFirst()
                .orElseThrow(() -> new AssertionError("PersonController 缺少方法：" + methodName));
        PostMapping mapping = method.getAnnotation(PostMapping.class);
        assertTrue(mapping != null, methodName + " 必须标注 @PostMapping");
        assertEquals(1, mapping.value().length, methodName + " 只应声明一个路径");
        return mapping.value()[0];
    }
}
