package com.team.capacity.auth.dto;

import lombok.Data;

import javax.validation.constraints.NotBlank;
import java.io.Serializable;

/**
 * 只含角色 ID 的入参：角色详情 / 删除。
 */
@Data
public class RoleIdDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 角色 ID */
    @NotBlank(message = "角色 ID 不能为空")
    private String roleId;
}
