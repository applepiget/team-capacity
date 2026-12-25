package com.team.capacity.task;

import com.team.capacity.task.controller.TaskController;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;

import java.lang.reflect.Method;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 任务入口的路径契约测试：只锁「类级前缀 + 方法级路径」，不启动 Spring。
 *
 * <p>为什么值得为两行注解写测试：无令牌访问任何路径都会先被鉴权拦截器挡下（返回 1009），
 * 因此<b>用 curl 探活无法区分「接口存在」与「路径写错」</b>。路径一旦拼错，
 * 前端只会收到 1009 或 404，排查成本远高于这条断言。顺带挡住「两条方法映射到同一路径」
 * 这类要到启动时才炸的错误。</p>
 */
@DisplayName("M-02 任务接口路径契约")
class TaskControllerMappingTest {

    @Test
    @DisplayName("类级前缀固定为 /udp-aplt/team/task")
    void shouldKeepClassLevelPrefix() {
        RequestMapping mapping = TaskController.class.getAnnotation(RequestMapping.class);
        assertTrue(mapping != null, "TaskController 必须有 @RequestMapping");
        assertEquals(Arrays.asList("/udp-aplt/team/task"), Arrays.asList(mapping.value()));
    }

    @Test
    @DisplayName("P1 两视图映射到契约登记的路径（API-12 / API-22）")
    void shouldMapP1ViewPaths() {
        assertEquals("/milestoneUpcoming", postPathOf("milestoneUpcoming"));
        assertEquals("/deliveryStats", postPathOf("deliveryStats"));
    }

    @Test
    @DisplayName("P0 六条与改工作量共 7 条路径不被新接口挤掉")
    void shouldKeepP0Paths() {
        assertEquals("/list", postPathOf("list", Object.class));
        assertEquals("/detail", postPathOf("detail", Object.class));
        assertEquals("/create", postPathOf("create", Object.class));
        assertEquals("/update", postPathOf("update", Object.class));
        assertEquals("/delete", postPathOf("delete", Object.class));
        assertEquals("/changeStatus", postPathOf("changeStatus", Object.class));
        assertEquals("/updateWorkload", postPathOf("updateWorkload", Object.class));
    }

    @Test
    @DisplayName("批量删除 / 批量编辑映射到契约登记的路径（全部 POST）")
    void shouldMapBatchPaths() {
        assertEquals("/batchDelete", postPathOf("batchDelete", Object.class));
        assertEquals("/batchUpdate", postPathOf("batchUpdate", Object.class));
    }

    /**
     * 取指定方法上的 {@code @PostMapping} 路径。
     *
     * @param methodName 方法名
     * @return 方法级路径
     */
    private String postPathOf(String methodName) {
        Method method = Arrays.stream(TaskController.class.getDeclaredMethods())
                .filter(item -> item.getName().equals(methodName))
                .findFirst()
                .orElseThrow(() -> new AssertionError("TaskController 缺少方法：" + methodName));
        PostMapping mapping = method.getAnnotation(PostMapping.class);
        assertTrue(mapping != null, methodName + " 必须标注 @PostMapping");
        assertEquals(1, mapping.value().length, methodName + " 只应声明一个路径");
        return mapping.value()[0];
    }

    /**
     * 带参重载版：按「方法名 + 第一个参数类型」定位，避免同名重载歧义。
     *
     * @param methodName     方法名
     * @param firstParamType 第一个参数类型；传 Object.class 表示不校验具体类型
     * @return 方法级路径
     */
    private String postPathOf(String methodName, Class<?> firstParamType) {
        Method method = Arrays.stream(TaskController.class.getDeclaredMethods())
                .filter(item -> item.getName().equals(methodName))
                .filter(item -> firstParamType == Object.class
                        || (item.getParameterTypes().length > 0
                        && item.getParameterTypes()[0].equals(firstParamType)))
                .findFirst()
                .orElseThrow(() -> new AssertionError("TaskController 缺少方法：" + methodName));
        PostMapping mapping = method.getAnnotation(PostMapping.class);
        assertTrue(mapping != null, methodName + " 必须标注 @PostMapping");
        return mapping.value()[0];
    }
}
