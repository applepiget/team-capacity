package com.team.capacity.person.entity;

import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 人员档案实体，对应 team_person。
 */
@Data
@TableName("team_person")
public class PersonEntity implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 主键，应用层雪花生成 */
    @TableId(type = IdType.INPUT)
    private String id;

    /** 姓名，全局唯一（含离场） */
    private String personName;

    /** 类型：1 自有 / 2 外援 */
    private Integer personType;

    /** 状态：1 在岗 / 2 离场 / 3 请假 */
    private Integer status;

    /** 是否计入产能：1 是 / 0 否 */
    private Integer capacityFlag;

    /** 备注，可清空：updateStrategy=IGNORED 才会把 null 真正写进库 */
    @TableField(updateStrategy = FieldStrategy.IGNORED)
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
