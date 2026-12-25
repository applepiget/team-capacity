package com.team.capacity.auth.vo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

/**
 * 角色精简视图：登录响应、账号列表与 AuthUser 使用。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class RoleBriefVO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 角色 ID */
    private String roleId;

    /** 角色编码 */
    private String roleCode;

    /** 角色名称 */
    private String roleName;
}
