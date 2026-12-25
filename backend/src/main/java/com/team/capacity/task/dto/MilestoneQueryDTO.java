package com.team.capacity.task.dto;

import lombok.Data;

import java.io.Serializable;

/**
 * 里程碑临近查询入参。
 *
 * <p>{@code days} 可缺省：缺省时取 M-04 配置的「里程碑临近天数」（默认 7），
 * 这样「改配置 → 页面口径跟着变」，不需要前端各写一个默认值。</p>
 */
@Data
public class MilestoneQueryDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 临近天数，0~30；缺省取系统配置 */
    private Integer days;
}
