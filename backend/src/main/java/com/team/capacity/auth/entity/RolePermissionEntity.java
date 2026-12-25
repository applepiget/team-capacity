package com.team.capacity.auth.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 角色权限点实体，对应 team_role_permission。
 *
 * <p>只存权限点编码（PermissionEnum.permCode）；内置 manager 角色的权限不入此表，运行时视为全部权限。</p>
 */
@Data
@TableName("team_role_permission")
public class RolePermissionEntity implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 主键（雪花） */
    @TableId(type = IdType.INPUT)
    private String id;

    /** 角色 ID */
    private String roleId;

    /** 权限点编码 */
    private String permCode;

    /** 创建时间 */
    private LocalDateTime createdAt;

    /** 创建人 */
    private String createdBy;
}
