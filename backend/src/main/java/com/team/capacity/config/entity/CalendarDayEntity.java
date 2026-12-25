package com.team.capacity.config.entity;

import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 工作日历例外日实体，对应 team_calendar_day。
 *
 * <p>只存与默认规则（周一至周五上班）不一致的日期：
 * {@code dayType=1} 覆盖为工作日（调休上班），{@code dayType=2} 覆盖为休息日（节假日）。
 * 表里不存 {@code 0}：「回到默认」等价于删行。</p>
 */
@Data
@TableName("team_calendar_day")
public class CalendarDayEntity implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 例外日 ID，应用层雪花生成 */
    @TableId(type = IdType.INPUT)
    private String id;

    /** 日期，唯一（uk_cal_date） */
    private LocalDate calendarDate;

    /** 例外类型：1 工作日 / 2 休息日 */
    private Integer dayType;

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
