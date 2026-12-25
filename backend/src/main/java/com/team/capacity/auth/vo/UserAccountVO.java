package com.team.capacity.auth.vo;

import lombok.Data;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

/**
 * 账号列表项视图。
 */
@Data
public class UserAccountVO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 账号 ID */
    private String userId;

    /** 登录账号 */
    private String username;

    /** 绑定人员 ID，可空 */
    private String personId;

    /** 绑定人员姓名；人员已删除时为 null */
    private String personName;

    /** 绑定人员是否已删除 */
    private Boolean personDeleted;

    /** 角色列表（多角色） */
    private List<RoleBriefVO> roles = new ArrayList<>();

    /** 状态：1 启用 / 0 停用 */
    private Integer status;

    /** 是否需强制改密 */
    private Boolean mustChangePwd;

    /** 最近登录时间 yyyy-MM-dd HH:mm:ss */
    private String lastLoginAt;

    /** 创建时间 yyyy-MM-dd HH:mm:ss */
    private String createdAt;
}
