package com.team.capacity.line.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 条线证明图片实体，对应 team_line_proof_file（上传后可选绑定加减分记录）。
 */
@Data
@TableName("team_line_proof_file")
public class LineProofFileEntity implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 文件 ID */
    @TableId(type = IdType.INPUT)
    private String id;

    /** 绑定的加减分记录 ID（提交后回填；未绑定为 NULL） */
    private String recordId;

    /** 上传人人员 ID */
    private String uploaderPersonId;

    /** 原始文件名 */
    private String fileName;

    /** MIME 类型 */
    private String contentType;

    /** 文件大小（字节） */
    private Integer fileSize;

    /** 存储相对路径 */
    private String storagePath;

    /** 上传时间 */
    private LocalDateTime createdAt;
}
