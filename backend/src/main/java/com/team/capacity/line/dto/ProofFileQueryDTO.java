package com.team.capacity.line.dto;

import lombok.Data;

import java.io.Serializable;

/**
 * 证明图片读取入参。
 */
@Data
public class ProofFileQueryDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 文件 ID */
    private String fileId;
}
