package com.team.capacity.auth.vo;

import lombok.Data;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

/**
 * 登录 / 当前用户响应：令牌（仅登录返回）、身份、多角色、权限点并集与数据范围。
 */
@Data
public class LoginVO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** JWT 字符串（/auth/me 时不返回） */
    private String token;

    /** 过期时间 yyyy-MM-dd HH:mm:ss（/auth/me 时不返回） */
    private String expiresAt;

    /** 账号 ID */
    private String userId;

    /** 登录账号 */
    private String username;

    /** 绑定人员 ID，可为空 */
    private String personId;

    /** 绑定人员姓名，可为空 */
    private String personName;

    /** 启用角色列表 */
    private List<RoleBriefVO> roles = new ArrayList<>();

    /** 权限点并集（可配置权限点；manager 为全部） */
    private List<String> permissions = new ArrayList<>();

    /** 数据范围：ALL / OWN */
    private String dataScope;

    /** 是否需强制改密 */
    private Boolean mustChangePwd;
}
