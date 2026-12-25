package com.team.capacity.task.dto;

import lombok.Data;

import java.io.Serializable;

/**
 * 版本交付统计入参。
 */
@Data
public class DeliveryStatsQueryDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 年份，缺省为业务时区当前年 */
    private Integer year;
}
