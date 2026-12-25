package com.team.capacity.line.vo;

import lombok.Data;

import java.io.Serializable;

/**
 * 新增条线结果。
 */
@Data
public class LineCreateVO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 新维度 ID */
    private String lineId;
}
