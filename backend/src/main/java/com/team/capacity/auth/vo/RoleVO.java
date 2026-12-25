package com.team.capacity.auth.vo;

import lombok.Data;

import java.io.Serializable;

/**
 * 角色列表项视图。
 */
@Data
public class RoleVO implements Serializable {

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

    /** 数据范围名称 */
    private String dataScopeDesc;

    /** 状态：1 启用 / 0 停用 */
    private Integer status;

    /** 排序号 */
    private Integer sortNo;

    /** 绑定账号数 */
    private Integer userCount;

    /** 权限点数（manager 为全部可配置权限点数） */
    private Integer permCount;
}
