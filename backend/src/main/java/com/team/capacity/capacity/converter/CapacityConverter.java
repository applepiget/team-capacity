package com.team.capacity.capacity.converter;

import com.team.capacity.capacity.domain.AllocatedTask;
import com.team.capacity.capacity.domain.CapacityInput;
import com.team.capacity.capacity.domain.CapacityResult;
import com.team.capacity.capacity.domain.PersonAllocation;
import com.team.capacity.capacity.enums.AlertLevelEnum;
import com.team.capacity.capacity.vo.CapacitySummaryVO;
import com.team.capacity.capacity.vo.CapacityTaskVO;
import com.team.capacity.capacity.vo.PersonLoadItemVO;
import com.team.capacity.capacity.vo.TrendPointVO;
import com.team.capacity.person.vo.CapacityPersonVO;
import com.team.capacity.task.vo.TaskSliceVO;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * 核算结果 → 视图：日期格式、级别文案、明细列表都在此单点生成，前端不重算（§8.4）。
 *
 * <p>{@code alertLevelDesc} 由后端给出而不是前端按码硬编码，是为了让「码」与「文案」只有一份，
 * 否则改文案要改两处，迟早不一致。</p>
 */
public final class CapacityConverter {

    /** 接口日期格式，全项目统一 */
    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd");

    private CapacityConverter() {
    }

    /**
     * 组装区间核算视图（API-13）。
     *
     * @param input    本次核算入参（口径字段原样回传，供页面脚注）
     * @param result   核算结果
     * @param dayCount 区间自然日数
     * @return 区间视图
     */
    public static CapacitySummaryVO toSummaryVO(CapacityInput input, CapacityResult result, int dayCount) {
        List<CapacityTaskVO> breakdown = new ArrayList<>(result.getRows().size());
        for (AllocatedTask row : result.getRows()) {
            breakdown.add(toTaskVO(row));
        }
        CapacitySummaryVO vo = new CapacitySummaryVO();
        vo.setStartDate(formatDate(input.getStartDate()));
        vo.setEndDate(formatDate(input.getEndDate()));
        vo.setDayCount(dayCount);
        vo.setWorkdayCount(input.getWorkdayCount());
        vo.setCapacityPersonCount(input.getCapacityPersonCount());
        vo.setSaturationFactor(input.getSaturationFactor());
        vo.setOnlineExcluded(input.getOnlineExcluded());
        vo.setIncludedStatus(input.getIncludedStatus());
        vo.setTaskCount(breakdown.size());
        vo.setWorkload(result.getWorkload());
        vo.setCapacity(result.getCapacity());
        vo.setGap(result.getGap());
        vo.setGapRatio(result.getGapRatio());
        vo.setAlertLevel(result.getAlertLevel());
        vo.setAlertLevelDesc(AlertLevelEnum.descOf(result.getAlertLevel()));
        vo.setBreakdown(breakdown);
        return vo;
    }

    /**
     * 明细单行。
     *
     * @param row 任务归属结果
     * @return 明细视图
     */
    public static CapacityTaskVO toTaskVO(AllocatedTask row) {
        TaskSliceVO task = row.getTask();
        CapacityTaskVO vo = new CapacityTaskVO();
        vo.setTaskId(task.getTaskId());
        vo.setTaskNo(task.getTaskNo());
        vo.setTaskName(task.getTaskName());
        vo.setStatus(task.getStatus());
        vo.setStatusDesc(task.getStatusDesc());
        vo.setWorkload(task.getWorkload());
        vo.setPlanStartDate(formatDate(task.getPlanStartDate()));
        vo.setPlanEndDate(formatDate(task.getPlanEndDate()));
        vo.setPlanDays(row.getPlanDays());
        vo.setProdDate(formatDate(task.getProdDate()));
        vo.setAllocated(row.getAllocated());
        return vo;
    }

    /**
     * 人员负载单行：把「分摊结果」与「人员信息」拼在一起。
     *
     * <p>人员信息只取 {@link CapacityPersonVO} 已有字段，不再回查人员表 ——
     * 一次核算里人员快照必须是同一份，回查会引入第二次读取的并发差异。</p>
     *
     * @param allocation 分摊结果
     * @param person     人员信息，不能为 null（split 只对名单内人员产出）
     * @return 负载行
     */
    public static PersonLoadItemVO toLoadItem(PersonAllocation allocation, CapacityPersonVO person) {
        return new PersonLoadItemVO(
                allocation.getPersonId(),
                person.getPersonName(),
                person.getPersonType(),
                person.getPersonTypeDesc(),
                allocation.getTaskCount(),
                allocation.getWorkload(),
                allocation.getCapacity(),
                allocation.getGap(),
                allocation.getLoadRatio(),
                allocation.getAlertLevel(),
                AlertLevelEnum.descOf(allocation.getAlertLevel()));
    }

    /**
     * 趋势单点：一个月仅取对外五值 + 定级。
     *
     * @param month        月份，yyyy-MM
     * @param workdayCount 当月工作日数
     * @param result       当月核算结果
     * @return 趋势点
     */
    public static TrendPointVO toTrendPoint(String month, int workdayCount, CapacityResult result) {
        return new TrendPointVO(
                month,
                workdayCount,
                result.getWorkload(),
                result.getCapacity(),
                result.getGap(),
                result.getGapRatio(),
                result.getAlertLevel(),
                AlertLevelEnum.descOf(result.getAlertLevel()));
    }

    /**
     * 日期格式化，null 原样返回 null。
     *
     * @param date 日期
     * @return yyyy-MM-dd
     */
    public static String formatDate(LocalDate date) {
        return date == null ? null : DATE_FORMATTER.format(date);
    }
}
