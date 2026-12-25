package com.team.capacity.auth.vo;

import lombok.Data;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

/**
 * 角色详情视图：基本信息 + 已勾选权限点（manager 返回全部可配置权限点）。
 */
@Data
public class RoleDetailVO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 角色 ID */
    private String roleId;

    /** 角色编码 */
    private String roleCode;

    /** 角色名称 */
    private String roleName;

    /** 角色描述 */
    private String description;

    /** 是否内置角色：1 是 / 0 自定义 */
    private Integer isSystem;

    /** 数据范围：ALL / OWN */
    private String dataScope;

    /** 状态：1 启用 / 0 停用 */
    private Integer status;

    /** 权限点编码集合 */
    private List<String> permissionCodes = new ArrayList<>();
}
