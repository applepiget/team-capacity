package com.team.capacity.line.dto;

import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;

/**
 * 新增主观评价入参。
 */
@Data
public class EvaluationCreateDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 被评人人员 ID */
    private String evaluateePersonId;

    /** 分数（0.00~100.00，最多 2 位小数） */
    private BigDecimal score;

    /** 备注（选填，≤200 字符） */
    private String remark;

    /** 幂等请求号（前端每次弹窗生成；可空） */
    private String requestId;
}
