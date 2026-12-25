package com.team.capacity.auth.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 账号角色关联实体，对应 team_user_role（多角色）。
 */
@Data
@TableName("team_user_role")
public class UserRoleEntity implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 主键（雪花） */
    @TableId(type = IdType.INPUT)
    private String id;

    /** 账号 ID */
    private String userId;

    /** 角色 ID */
    private String roleId;

    /** 创建时间 */
    private LocalDateTime createdAt;

    /** 创建人 */
    private String createdBy;
}
