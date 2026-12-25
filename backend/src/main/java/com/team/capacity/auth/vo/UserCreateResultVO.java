package com.team.capacity.auth.vo;

import lombok.Data;

import java.io.Serializable;

/**
 * 新建账号结果（初始密码仅此响应返回一次；管理员未留空时该字段为 null）。
 */
@Data
public class UserCreateResultVO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 账号 ID */
    private String userId;

    /** 登录账号 */
    private String username;

    /** 初始密码（一次性展示，不落库明文） */
    private String initialPassword;
}
