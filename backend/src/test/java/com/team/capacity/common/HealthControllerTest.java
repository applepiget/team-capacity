package com.team.capacity.common;

import com.team.capacity.common.health.HealthController;
import com.team.capacity.common.health.HealthMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 无凭据健康检查接口单测。
 */
@DisplayName("健康检查接口")
class HealthControllerTest {

    @Test
    @DisplayName("SELECT 1 返回 1 时状态 UP")
    void shouldReturnUp() {
        HealthMapper mapper = mock(HealthMapper.class);
        when(mapper.ping()).thenReturn(1);

        HealthController controller = new HealthController(mapper);
        assertEquals(200, controller.health().getCode());
        assertEquals("UP", controller.health().getData().get("status"));
    }

    @Test
    @DisplayName("探测异常结果时状态 DOWN")
    void shouldReturnDown() {
        HealthMapper mapper = mock(HealthMapper.class);
        when(mapper.ping()).thenReturn(0);

        HealthController controller = new HealthController(mapper);
        assertEquals("DOWN", controller.health().getData().get("status"));
    }
}
