package com.team.capacity.config.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 全局配置实体，对应 team_setting。
 *
 * <p>单行表：主键恒为 {@code 1}，主键本身即「全局只有一行」的约束，
 * 因此没有业务主键字段，也没有唯一键。</p>
 */
@Data
@TableName("team_setting")
public class SettingEntity implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 主键，固定为 1（单行配置） */
    @TableId(type = IdType.INPUT)
    private Integer id;

    /** 饱和度系数，DECIMAL(4,2)，0.50~3.00 */
    private BigDecimal saturationFactor;

    /** 已投产是否移出已排期：1 移出 / 0 保留 */
    private Integer onlineExcluded;

    /** 里程碑临近天数，1~30 */
    private Integer nearDays;

    /** 创建时间 */
    private LocalDateTime createdAt;

    /** 更新时间 */
    private LocalDateTime updatedAt;

    /** 创建人 */
    private String createdBy;

    /** 更新人 */
    private String updatedBy;
}
