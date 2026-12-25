package com.team.capacity.line.dto;

import lombok.Data;

import java.io.Serializable;

/**
 * 编辑条线入参。
 */
@Data
public class LineUpdateDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 维度 ID */
    private String lineId;

    /** 维度名称（1~30 字符） */
    private String lineName;

    /** 负责人人员 ID（可空=待分配） */
    private String leaderPersonId;

    /** 维度说明（选填，≤200 字符） */
    private String description;
}
