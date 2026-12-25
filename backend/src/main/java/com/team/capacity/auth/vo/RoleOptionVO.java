package com.team.capacity.auth.vo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

/**
 * 角色精简选项：供账号管理页角色多选下拉。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class RoleOptionVO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 角色 ID */
    private String roleId;

    /** 角色编码 */
    private String roleCode;

    /** 角色名称 */
    private String roleName;

    /** 是否内置角色：1 是 / 0 自定义 */
    private Integer isSystem;
}
