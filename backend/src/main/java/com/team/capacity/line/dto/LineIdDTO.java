package com.team.capacity.line.dto;

import lombok.Data;

import java.io.Serializable;

/**
 * 仅含维度 ID 的入参（删除条线）。
 */
@Data
public class LineIdDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 维度 ID */
    private String lineId;
}
