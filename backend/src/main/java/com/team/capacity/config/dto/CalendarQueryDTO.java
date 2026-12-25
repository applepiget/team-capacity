package com.team.capacity.config.dto;

import lombok.Data;

import javax.validation.constraints.NotNull;
import java.io.Serializable;

/**
 * 按年月读日历入参。
 *
 * <p>年月用两个整数而不是 {@code yyyy-MM} 字符串：字符串要解析，解析就要处理
 * {@code 2026-3}、{@code 2026/03} 这类变体，而整数没有变体。</p>
 */
@Data
public class CalendarQueryDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 年 */
    @NotNull(message = "年份不能为空")
    private Integer year;

    /** 月，1~12 */
    @NotNull(message = "月份不能为空")
    private Integer month;
}
