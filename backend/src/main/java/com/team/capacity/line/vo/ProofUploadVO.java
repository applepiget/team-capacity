package com.team.capacity.line.vo;

import lombok.Data;

import java.io.Serializable;

/**
 * 证明图片上传结果。
 */
@Data
public class ProofUploadVO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 文件 ID（提交加减分时通过 proofFileIds 绑定） */
    private String fileId;

    /** 原始文件名 */
    private String fileName;

    /** MIME 类型 */
    private String contentType;

    /** 大小（字节） */
    private Integer size;
}
