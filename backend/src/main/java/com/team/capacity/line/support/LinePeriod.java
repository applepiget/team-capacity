package com.team.capacity.line.support;

import com.team.capacity.common.exception.BizException;
import com.team.capacity.common.exception.ErrorCode;
import com.team.capacity.line.enums.LinePeriodTypeEnum;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 条线统计周期：把「年度 / 季度 / 月度 + 年 + 期号」解析为 [start, end) 时间区间与展示文案。
 *
 * <p>年度=自然年；季度=自然季度（1~4）；月度=自然月（1~12）。当前周期可写，历史周期只读，
 * 不允许选择未来周期（由年度参数与系统当前日期共同约束）。</p>
 */
public final class LinePeriod {

    private final int year;

    private final LinePeriodTypeEnum type;

    /** 月（1~12）或季度（1~4）；年度为 null */
    private final Integer periodNo;

    /** 区间起（含） */
    private final LocalDateTime start;

    /** 区间止（不含） */
    private final LocalDateTime end;

    /** 展示文案 */
    private final String label;

    private LinePeriod(int year, LinePeriodTypeEnum type, Integer periodNo,
                       LocalDateTime start, LocalDateTime end, String label) {
        this.year = year;
        this.type = type;
        this.periodNo = periodNo;
        this.start = start;
        this.end = end;
        this.label = label;
    }

    /**
     * 解析统计周期：年度已由调用方校验（MIN_YEAR ~ 当前年）。
     *
     * @param year        已校验的统计年度
     * @param typeRaw     周期粒度（空视为 YEAR）
     * @param periodNoRaw 期号：月 1~12 / 季度 1~4；空取当前年默认当前期、历史年默认最后一期
     * @return 规范化周期
     */
    public static LinePeriod resolve(int year, String typeRaw, Integer periodNoRaw) {
        LocalDate today = LocalDate.now();
        int currentYear = today.getYear();
        int currentMonth = today.getMonthValue();
        int currentQuarter = (currentMonth - 1) / 3 + 1;
        LinePeriodTypeEnum type;
        if (typeRaw == null || typeRaw.trim().isEmpty()) {
            type = LinePeriodTypeEnum.YEAR;
        } else {
            type = LinePeriodTypeEnum.fromCode(typeRaw);
            if (type == null) {
                throw new BizException(ErrorCode.PARAM_INVALID, "统计周期粒度不合法，可选 YEAR / QUARTER / MONTH");
            }
        }
        if (year > currentYear) {
            throw new BizException(ErrorCode.PARAM_INVALID, "不能选择未来年度");
        }
        Integer no = periodNoRaw;
        LocalDateTime start;
        String label;
        switch (type) {
            case YEAR:
                no = null;
                start = LocalDateTime.of(year, 1, 1, 0, 0);
                label = year + "年度";
                break;
            case QUARTER:
                if (no == null) {
                    no = year == currentYear ? currentQuarter : 4;
                }
                if (no < 1 || no > 4) {
                    throw new BizException(ErrorCode.PARAM_INVALID, "季度须为 1~4");
                }
                if (year == currentYear && no > currentQuarter) {
                    throw new BizException(ErrorCode.PARAM_INVALID, "不能选择未来季度");
                }
                start = LocalDateTime.of(year, (no - 1) * 3 + 1, 1, 0, 0);
                label = year + "年第" + no + "季度";
                break;
            case MONTH:
                if (no == null) {
                    no = year == currentYear ? currentMonth : 12;
                }
                if (no < 1 || no > 12) {
                    throw new BizException(ErrorCode.PARAM_INVALID, "月份须为 1~12");
                }
                if (year == currentYear && no > currentMonth) {
                    throw new BizException(ErrorCode.PARAM_INVALID, "不能选择未来月份");
                }
                start = LocalDateTime.of(year, no, 1, 0, 0);
                label = year + "年" + no + "月";
                break;
            default:
                throw new BizException(ErrorCode.PARAM_INVALID, "统计周期粒度不合法");
        }
        LocalDateTime end = type == LinePeriodTypeEnum.YEAR ? start.plusYears(1)
                : (type == LinePeriodTypeEnum.QUARTER ? start.plusMonths(3) : start.plusMonths(1));
        return new LinePeriod(year, type, no, start, end, label);
    }

    /**
     * 是否当前周期（可写）；历史周期为 false。
     *
     * @return true 表示当前周期
     */
    public boolean isCurrent() {
        return isCurrentAt(LocalDateTime.now());
    }

    /**
     * 指定时刻是否落在本周期内。
     *
     * @param time 时刻
     * @return true 表示在 [start, end) 内
     */
    public boolean contains(LocalDateTime time) {
        return time != null && !time.isBefore(start) && time.isBefore(end);
    }

    /**
     * 指定时刻是否处于当前周期。
     *
     * @param now 当前时刻
     * @return true 表示当前周期
     */
    public boolean isCurrentAt(LocalDateTime now) {
        return contains(now);
    }

    public int getYear() {
        return year;
    }

    public LinePeriodTypeEnum getType() {
        return type;
    }

    public Integer getPeriodNo() {
        return periodNo;
    }

    public LocalDateTime getStart() {
        return start;
    }

    public LocalDateTime getEnd() {
        return end;
    }

    public String getLabel() {
        return label;
    }
}
