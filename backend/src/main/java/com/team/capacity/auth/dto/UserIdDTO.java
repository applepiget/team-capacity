package com.team.capacity.auth.dto;

import lombok.Data;

import javax.validation.constraints.NotBlank;
import java.io.Serializable;

/**
 * 只含账号 ID 的入参：重置密码。
 */
@Data
public class UserIdDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 账号 ID */
    @NotBlank(message = "账号 ID 不能为空")
    private String userId;
}
