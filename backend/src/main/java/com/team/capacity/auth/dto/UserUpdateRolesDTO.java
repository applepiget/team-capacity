package com.team.capacity.auth.dto;

import lombok.Data;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotEmpty;
import java.io.Serializable;
import java.util.List;

/**
 * 修改账号角色入参（多选，全量替换）。
 */
@Data
public class UserUpdateRolesDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 账号 ID */
    @NotBlank(message = "账号 ID 不能为空")
    private String userId;

    /** 新的角色 ID 列表，至少 1 个 */
    @NotEmpty(message = "请至少选择一个角色")
    private List<String> roleIds;
}
