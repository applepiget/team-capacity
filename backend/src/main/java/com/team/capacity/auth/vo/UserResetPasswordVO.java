package com.team.capacity.auth.vo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

/**
 * 重置密码结果：临时密码仅此响应返回一次。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class UserResetPasswordVO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 账号 ID */
    private String userId;

    /** 临时密码（一次性展示） */
    private String tempPassword;
}
