package com.team.capacity.common.health;

import com.team.capacity.common.api.Result;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Collections;
import java.util.Map;

/**
 * 无凭据健康检查接口（部署脚本 / 监控探针使用）。
 *
 * <p>与 {@code auth/login} 同在认证白名单，仅执行 {@code SELECT 1}，
 * 不读取也不暴露任何业务数据；真实查库可同时证明 Web 层与数据源均可用，
 * 且不受管理员首次登录强制改密影响。</p>
 */
@RestController
@RequestMapping("/udp-aplt/team")
public class HealthController {

    private final HealthMapper healthMapper;

    public HealthController(HealthMapper healthMapper) {
        this.healthMapper = healthMapper;
    }

    /**
     * 健康检查：数据源连通则返回 code=200 / data.status=UP。
     *
     * @return 统一响应信封
     */
    @PostMapping("/health")
    public Result<Map<String, String>> health() {
        int ping = healthMapper.ping();
        return Result.ok(Collections.singletonMap("status", ping == 1 ? "UP" : "DOWN"));
    }
}
