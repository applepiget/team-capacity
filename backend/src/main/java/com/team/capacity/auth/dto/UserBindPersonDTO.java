package com.team.capacity.auth.dto;

import lombok.Data;

import javax.validation.constraints.NotBlank;
import java.io.Serializable;

/**
 * 修改账号绑定人员入参：personId 留空表示解绑。
 */
@Data
public class UserBindPersonDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 账号 ID */
    @NotBlank(message = "账号 ID 不能为空")
    private String userId;

    /** 绑定人员 ID（可空；为空表示解除绑定） */
    private String personId;
}
