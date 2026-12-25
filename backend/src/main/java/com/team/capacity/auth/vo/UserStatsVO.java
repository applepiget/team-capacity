package com.team.capacity.auth.vo;

import lombok.Data;

import java.io.Serializable;

/**
 * 账号统计视图（账号管理页概览卡片）。
 */
@Data
public class UserStatsVO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 账号总数 */
    private Long total = 0L;

    /** 启用账号数 */
    private Long enabledCount = 0L;

    /** 停用账号数 */
    private Long disabledCount = 0L;

    /** 待改密账号数（首次登录 / 被重置密码后尚未改密） */
    private Long mustChangePwdCount = 0L;
}
