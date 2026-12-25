package com.team.capacity.capacity.dto;

import lombok.Data;

import java.io.Serializable;

/**
 * 区间核算入参：summary 与 personLoad 共用。
 *
 * <p>日期用字符串接收，解析与校验都在 Service：区间缺失/格式错按契约统一报
 * {@code 2003}（而不是 {@code @NotBlank} 的 {@code 1001}），错误码要能被前端按「区间问题」识别。</p>
 */
@Data
public class CapacityRangeDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 区间开始，yyyy-MM-dd */
    private String startDate;

    /** 区间结束，yyyy-MM-dd */
    private String endDate;
}
