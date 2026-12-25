package com.team.capacity.line.dto;

import lombok.Data;

import java.io.Serializable;

/**
 * 撤销加减分记录入参。
 */
@Data
public class ScoreRevokeDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 记录 ID */
    private String recordId;

    /** 撤销原因（2~200 字符） */
    private String reason;
}
