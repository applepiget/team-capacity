package com.team.capacity.config.dto;

import lombok.Data;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;
import javax.validation.constraints.Size;
import java.io.Serializable;

/**
 * 单日日历变更入参。
 */
@Data
public class CalendarDaySaveDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 日期，格式 yyyy-MM-dd；真实性（2026-02-30）由 Service 校验 */
    @NotBlank(message = "日期不能为空")
    private String calendarDate;

    /** 0 删除例外回到默认 / 1 设为工作日 / 2 设为休息日 */
    @NotNull(message = "日历类型不能为空")
    private Integer dayType;

    /** 备注，可空 */
    @Size(max = 100, message = "备注不能超过100个字符")
    private String remark;
}
