package com.team.capacity.line.dto;

import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;
import java.util.List;

/**
 * 新增加减分入参（本人加分时证明选填，可传文字与图片）。
 */
@Data
public class ScoreCreateDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 维度 ID */
    private String lineId;

    /** 成员人员 ID */
    private String memberPersonId;

    /** 方向：1 加分 / 2 减分 */
    private Integer direction;

    /** 分值幅度（0.01~20.00，最多 2 位小数） */
    private BigDecimal amount;

    /** 原因（2~200 字符） */
    private String reason;

    /** 文字证明（选填，≤500 字符） */
    private String proofText;

    /** 图片证明文件 ID 列表（选填，≤3 张，须为本人上传的未绑定文件） */
    private List<String> proofFileIds;

    /** 幂等请求号（前端每次弹窗生成；可空） */
    private String requestId;
}
