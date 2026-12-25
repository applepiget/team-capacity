package com.team.capacity.config.dto;

import lombok.Data;

import javax.validation.Valid;
import javax.validation.constraints.NotEmpty;
import javax.validation.constraints.NotNull;
import java.io.Serializable;
import java.util.List;

/**
 * 批量保存日历例外日入参。
 *
 * <p><b>只提交变更格</b>，未出现在 {@code days} 里的日期一律不动（方案 L-04）。
 * 若前端图省事提交整月 31 格，未改动的例外日会被 {@code dayType} 覆盖或按 0 删除。</p>
 */
@Data
public class CalendarSaveDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 年 */
    @NotNull(message = "年份不能为空")
    private Integer year;

    /** 月，1~12 */
    @NotNull(message = "月份不能为空")
    private Integer month;

    /** 变更格，非空且 ≤62 条（上限在 Service 校验，注解只拦空） */
    @Valid
    @NotEmpty(message = "请至少提交一天")
    private List<CalendarDaySaveDTO> days;
}
