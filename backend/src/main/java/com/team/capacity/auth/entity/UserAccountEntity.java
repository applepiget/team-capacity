package com.team.capacity.auth.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 登录账号实体，对应 team_user。
 *
 * <p>账号不物理删除，只停用；一个账号可绑定多个角色（{@code team_user_role}）。</p>
 */
@Data
@TableName("team_user")
public class UserAccountEntity implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 账号 ID（雪花，应用层生成） */
    @TableId(type = IdType.INPUT)
    private String id;

    /** 登录账号，统一小写存储 */
    private String username;

    /** 密码哈希（BCrypt） */
    private String passwordHash;

    /** 绑定人员 ID（可空，系统管理员可不绑） */
    private String personId;

    /** 账号状态：1 启用 / 0 停用 */
    private Integer status;

    /** 是否需强制改密：1 是 / 0 否 */
    private Integer mustChangePwd;

    /** 令牌版本：改密 / 重置 / 停用时 +1 */
    private Integer tokenVersion;

    /** 连续登录失败次数 */
    private Integer failedCount;

    /** 锁定截止时间 */
    private LocalDateTime lockedUntil;

    /** 最近成功登录时间 */
    private LocalDateTime lastLoginAt;

    /** 最近改密 / 重置时间 */
    private LocalDateTime pwdUpdatedAt;

    /** 备注 */
    private String remark;

    /** 创建时间 */
    private LocalDateTime createdAt;

    /** 更新时间 */
    private LocalDateTime updatedAt;

    /** 创建人 */
    private String createdBy;

    /** 更新人 */
    private String updatedBy;
}
