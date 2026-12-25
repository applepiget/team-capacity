package com.team.capacity.auth.dto;

import lombok.Data;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;
import java.io.Serializable;

/**
 * 角色启停用入参。
 */
@Data
public class RoleStatusDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 角色 ID */
    @NotBlank(message = "角色 ID 不能为空")
    private String roleId;

    /** 状态：1 启用 / 0 停用 */
    @NotNull(message = "状态不能为空")
    private Integer status;
}
