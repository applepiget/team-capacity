package com.team.capacity.auth.dto;

import lombok.Data;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.Size;
import java.io.Serializable;
import java.util.List;

/**
 * 新建 / 更新角色入参：基本信息 + 数据范围 + 权限点集合。
 *
 * <p>新建时无需 roleId（roleCode 必填）；更新时 roleId 必填（roleCode 忽略，不可修改）。</p>
 */
@Data
public class RoleSaveDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 角色 ID（更新必填） */
    private String roleId;

    /** 角色编码（新建必填）：小写字母开头，2~32 位小写字母/数字/下划线 */
    @Size(max = 32, message = "角色编码不能超过 32 个字符")
    private String roleCode;

    /** 角色名称 */
    @NotBlank(message = "角色名称不能为空")
    @Size(max = 50, message = "角色名称不能超过 50 个字符")
    private String roleName;

    /** 角色描述 */
    @Size(max = 200, message = "角色描述不能超过 200 个字符")
    private String description;

    /** 数据范围：ALL / OWN */
    @NotBlank(message = "请选择数据范围")
    private String dataScope;

    /** 权限点编码集合（可为空集合） */
    private List<String> permissionCodes;
}
