package com.team.capacity.capacity.dto;

import lombok.Data;

import javax.validation.constraints.NotNull;
import java.io.Serializable;

/**
 * 月度趋势入参。
 */
@Data
public class TrendQueryDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 月份数，1~12 */
    @NotNull(message = "月份数不能为空")
    private Integer months;

    /** 结束月份，yyyy-MM；缺省为服务器当前月（GMT+8） */
    private String endMonth;
}
