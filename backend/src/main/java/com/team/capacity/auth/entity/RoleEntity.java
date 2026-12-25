package com.team.capacity.auth.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 角色实体，对应 team_role。
 *
 * <p>内置 4 角色（isSystem=1）不可删除、不可停用、不可改编码；自定义角色可新建/编辑/停用/删除。
 * {@code dataScope}：ALL 全部数据 / OWN 仅本人相关。</p>
 */
@Data
@TableName("team_role")
public class RoleEntity implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 角色 ID（内置角色为固定可读串 role_xxx，自定义角色为雪花） */
    @TableId(type = IdType.INPUT)
    private String id;

    /** 角色编码（唯一，创建后不可改） */
    private String roleCode;

    /** 角色名称 */
    private String roleName;

    /** 角色描述 */
    private String description;

    /** 是否内置角色：1 是 / 0 自定义 */
    private Integer isSystem;

    /** 数据范围：ALL / OWN */
    private String dataScope;

    /** 状态：1 启用 / 0 停用 */
    private Integer status;

    /** 排序号 */
    private Integer sortNo;

    /** 创建时间 */
    private LocalDateTime createdAt;

    /** 更新时间 */
    private LocalDateTime updatedAt;

    /** 创建人 */
    private String createdBy;

    /** 更新人 */
    private String updatedBy;
}
