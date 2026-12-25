package com.team.capacity.auth.config;

import cn.hutool.core.util.StrUtil;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import javax.annotation.PostConstruct;

/**
 * 登录配置：密钥只允许来自环境变量 TEAM_JWT_SECRET；其余项有安全默认值。
 */
@Data
@Component
@ConfigurationProperties(prefix = "team.auth")
public class TeamAuthProperties {

    /** 默认令牌有效期（小时） */
    public static final int DEFAULT_EXPIRE_HOURS = 12;

    /** 默认连续失败上限 */
    public static final int DEFAULT_MAX_FAILED = 5;

    /** 默认锁定时长（分钟） */
    public static final int DEFAULT_LOCK_MINUTES = 15;

    /** 默认初始管理员账号名 */
    public static final String DEFAULT_ADMIN_USERNAME = "admin";

    /** 令牌签名密钥，长度不少于 32 位 */
    private String secret;

    /** 令牌有效期（小时） */
    private Integer expireHours = DEFAULT_EXPIRE_HOURS;

    /** 连续登录失败上限 */
    private Integer maxFailed = DEFAULT_MAX_FAILED;

    /** 锁定时长（分钟） */
    private Integer lockMinutes = DEFAULT_LOCK_MINUTES;

    /** 初始管理员账号名（仅账号表为空时创建一次） */
    private String adminUsername = DEFAULT_ADMIN_USERNAME;

    /** 初始管理员口令（账号表为空时必需；配置后首次登录强制改密） */
    private String adminPassword;

    /**
     * 启动期校验：缺失或过短直接拒绝启动，禁止默认密钥；其余项非法时回落默认值。
     */
    @PostConstruct
    public void validate() {
        if (StrUtil.isBlank(secret) || secret.trim().length() < 32) {
            throw new IllegalStateException("TEAM_JWT_SECRET 未配置或长度不足 32 位，拒绝启动");
        }
        if (expireHours == null || expireHours < 1) {
            expireHours = DEFAULT_EXPIRE_HOURS;
        }
        if (maxFailed == null || maxFailed < 1) {
            maxFailed = DEFAULT_MAX_FAILED;
        }
        if (lockMinutes == null || lockMinutes < 1) {
            lockMinutes = DEFAULT_LOCK_MINUTES;
        }
        if (StrUtil.isBlank(adminUsername)) {
            adminUsername = DEFAULT_ADMIN_USERNAME;
        } else {
            adminUsername = adminUsername.trim().toLowerCase();
        }
    }
}
