package com.team.capacity.line.dto;

import lombok.Data;

import java.io.Serializable;

/**
 * 年度查询入参（缺省当前年度）。
 */
@Data
public class YearQueryDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 统计年度（缺省当前自然年） */
    private Integer year;
}
