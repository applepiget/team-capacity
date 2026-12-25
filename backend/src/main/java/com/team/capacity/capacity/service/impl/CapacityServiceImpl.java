package com.team.capacity.capacity.service.impl;

import cn.hutool.core.util.StrUtil;
import com.team.capacity.capacity.converter.CapacityConverter;
import com.team.capacity.capacity.domain.AllocatedTask;
import com.team.capacity.capacity.domain.CapacityCalculator;
import com.team.capacity.capacity.domain.CapacityInput;
import com.team.capacity.capacity.domain.CapacityResult;
import com.team.capacity.capacity.domain.PersonAllocation;
import com.team.capacity.capacity.dto.CapacityRangeDTO;
import com.team.capacity.capacity.dto.TrendQueryDTO;
import com.team.capacity.capacity.service.CapacityService;
import com.team.capacity.capacity.vo.CapacitySummaryVO;
import com.team.capacity.capacity.vo.PersonLoadItemVO;
import com.team.capacity.capacity.vo.PersonLoadVO;
import com.team.capacity.capacity.vo.TrendPointVO;
import com.team.capacity.capacity.vo.TrendVO;
import com.team.capacity.common.exception.BizException;
import com.team.capacity.common.exception.ErrorCode;
import com.team.capacity.config.domain.SettingSnapshot;
import com.team.capacity.config.service.ConfigQueryService;
import com.team.capacity.person.service.PersonQueryService;
import com.team.capacity.person.vo.CapacityPersonVO;
import com.team.capacity.task.enums.TaskStatusEnum;
import com.team.capacity.task.service.TaskQueryService;
import com.team.capacity.task.vo.TaskMemberBriefVO;
import com.team.capacity.task.vo.TaskSliceVO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 产能核算实现：<b>取数编排 + 组装视图</b>，一行公式都不写（全部在 {@code CapacityCalculator}）。
 *
 * <p>三个接口共享同一个 {@link #snapshot} —— summary 与 personLoad 必须看到<b>同一份</b>
 * 人员、任务、参数快照，否则会出现「汇总说 P=5，负载表却只有 4 行」这种只在并发窗口里出现的矛盾。</p>
 */
@Slf4j
@Service
public class CapacityServiceImpl implements CapacityService {

    /** 日期入参格式（严格两位，避免 {@code 2026-3-1} 这类半合法写法被静默接受） */
    private static final DateTimeFormatter DATE_PARSER = DateTimeFormatter.ISO_LOCAL_DATE;

    /** 月份输出格式 */
    private static final DateTimeFormatter MONTH_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM");

    /** 「当前月」按业务时区判定，不用服务器默认时区（跨时区部署时月初会差一天） */
    private static final ZoneId BIZ_ZONE = ZoneId.of("Asia/Shanghai");

    /** 区间跨度上限（R-01） */
    private static final int MAX_RANGE_DAYS = 366;

    /** 趋势月份数下限（R-13） */
    private static final int MIN_MONTHS = 1;

    /** 趋势月份数上限（R-13） */
    private static final int MAX_MONTHS = 12;

    /**
     * 负载表排序：占比降序（过载在前），占比相同按姓名升序。
     *
     * <p>{@code loadRatio} 为 null 只发生在 {@code W=0}（整区间无工作日），此时全体人员的
     * 占比都是 null、产能都是 0，按姓名排序是唯一稳定的次序 —— 不能把 null 当 0 参与比较，
     * 否则「有活的人」会沉到「没活的人」下面。</p>
     */
    private static final Comparator<PersonLoadItemVO> LOAD_DESCENDING =
            Comparator.<PersonLoadItemVO, BigDecimal>comparing(
                            PersonLoadItemVO::getLoadRatio,
                            Comparator.nullsLast(Comparator.<BigDecimal>reverseOrder()))
                    .thenComparing(PersonLoadItemVO::getPersonName,
                            Comparator.nullsLast(Comparator.<String>naturalOrder()));

    private final ConfigQueryService configQueryService;

    private final PersonQueryService personQueryService;

    private final TaskQueryService taskQueryService;

    public CapacityServiceImpl(ConfigQueryService configQueryService,
                               PersonQueryService personQueryService,
                               TaskQueryService taskQueryService) {
        this.configQueryService = configQueryService;
        this.personQueryService = personQueryService;
        this.taskQueryService = taskQueryService;
    }

    @Override
    public CapacitySummaryVO summary(CapacityRangeDTO dto) {
        Snapshot snapshot = snapshot(dto);
        return CapacityConverter.toSummaryVO(snapshot.input, snapshot.result, snapshot.dayCount);
    }

    @Override
    public PersonLoadVO personLoad(CapacityRangeDTO dto) {
        Snapshot snapshot = snapshot(dto);
        // 只为「有归属」的任务取参与人：明细里不进的任务（重叠 0 天）对个人负载没有贡献，
        // 取回来也没人用，还会让分批次数白白翻倍。
        List<String> involvedTaskIds = new ArrayList<>(snapshot.result.getRows().size());
        for (AllocatedTask row : snapshot.result.getRows()) {
            involvedTaskIds.add(row.getTask().getTaskId());
        }
        Map<String, List<TaskMemberBriefVO>> memberMap = taskQueryService.mapMembersByTaskIds(involvedTaskIds);
        List<PersonAllocation> allocations = CapacityCalculator.split(
                snapshot.result.getRows(),
                snapshot.persons,
                memberMap,
                snapshot.input.getWorkdayCount(),
                snapshot.setting.getSaturationFactor());

        Map<String, CapacityPersonVO> personMap = new LinkedHashMap<>(snapshot.persons.size() * 2);
        for (CapacityPersonVO person : snapshot.persons) {
            personMap.put(person.getPersonId(), person);
        }

        List<PersonLoadItemVO> items = new ArrayList<>(allocations.size());
        int overloadedCount = 0;
        int idleCount = 0;
        for (PersonAllocation allocation : allocations) {
            CapacityPersonVO person = personMap.get(allocation.getPersonId());
            if (person == null) {
                // split 只对名单内人员产出，这里出现 null 说明两侧名单不同源，属于内部错误
                log.warn("分摊结果中的人员 {} 不在计产能名单内，已跳过", allocation.getPersonId());
                continue;
            }
            items.add(CapacityConverter.toLoadItem(allocation, person));
            if (allocation.getGap().signum() > 0) {
                overloadedCount++;
            }
            if (allocation.getWorkload().signum() == 0) {
                idleCount++;
            }
        }
        Collections.sort(items, LOAD_DESCENDING);

        return new PersonLoadVO(
                CapacityConverter.formatDate(snapshot.input.getStartDate()),
                CapacityConverter.formatDate(snapshot.input.getEndDate()),
                snapshot.input.getWorkdayCount(),
                snapshot.setting.getSaturationFactor(),
                items.size(),
                items,
                overloadedCount,
                idleCount);
    }

    @Override
    public TrendVO trend(TrendQueryDTO dto) {
        int months = validateMonths(dto);
        YearMonth endMonth = parseEndMonth(dto.getEndMonth());

        // 参数与人员名单只取一次：P 与系数是「当期口径」，不随月份变化。
        // 逐月重查同一份人员列表既浪费，也会让同一次趋势里出现两份不同的人员快照。
        SettingSnapshot setting = configQueryService.current();
        List<CapacityPersonVO> persons = personQueryService.listCapacityPersons();
        List<Integer> includedStatus = resolveIncludedStatus(setting);

        List<TrendPointVO> points = new ArrayList<>(months);
        for (int offset = months - 1; offset >= 0; offset--) {
            YearMonth month = endMonth.minusMonths(offset);
            LocalDate start = month.atDay(1);
            LocalDate end = month.atEndOfMonth();
            int workdayCount = configQueryService.countWorkdays(start, end);
            List<TaskSliceVO> tasks = taskQueryService.listByProdDateRange(start, end, includedStatus);
            CapacityInput input = new CapacityInput(start, end, persons.size(), workdayCount,
                    setting.getSaturationFactor(), setting.getOnlineExcluded(), includedStatus, tasks);
            CapacityResult result = CapacityCalculator.summarize(input);
            points.add(CapacityConverter.toTrendPoint(MONTH_FORMATTER.format(month), workdayCount, result));
        }

        return new TrendVO(months, points);
    }

    /**
     * 一次区间核算的完整快照：入参、结果、人员、自然日数。
     *
     * <p>把它单独拎出来，是因为 {@code summary} 与 {@code personLoad} 只差「要不要再取参与人」，
     * 前面的 5 步取数一模一样 —— 抄两遍就会出现「某天只改了其中一处」的经典缺陷。</p>
     *
     * @param dto 区间入参
     * @return 核算快照
     */
    private Snapshot snapshot(CapacityRangeDTO dto) {
        LocalDate[] range = parseRange(dto);
        LocalDate start = range[0];
        LocalDate end = range[1];

        SettingSnapshot setting = configQueryService.current();
        int workdayCount = configQueryService.countWorkdays(start, end);
        List<CapacityPersonVO> persons = personQueryService.listCapacityPersons();
        List<Integer> includedStatus = resolveIncludedStatus(setting);
        List<TaskSliceVO> tasks = taskQueryService.listByProdDateRange(start, end, includedStatus);

        CapacityInput input = new CapacityInput(start, end, persons.size(), workdayCount,
                setting.getSaturationFactor(), setting.getOnlineExcluded(), includedStatus, tasks);
        CapacityResult result = CapacityCalculator.summarize(input);
        int dayCount = (int) (ChronoUnit.DAYS.between(start, end) + 1);
        return new Snapshot(input, result, persons, setting, dayCount);
    }

    /**
     * 计入产能口径的状态集合，<b>从枚举标记派生</b>，不硬编码 {10,20,30,40}。
     *
     * <p>硬编码的问题不是「多打了几个数字」，而是新增状态时没有任何编译或测试会提醒你回来改这里；
     * 而 {@link TaskStatusEnum#isScheduled()} 已经声明了「产能口径的唯一依据」。</p>
     *
     * <p>已投产（50）单独处理：枚举标记为「不默认计入」，是否计入取决于 M-04 的
     * 「已投产移出已排期」开关（{@code onlineExcluded=0} 时计入）。60/70/80 恒定不计。</p>
     *
     * @param setting 配置快照
     * @return 状态码列表，按枚举声明顺序（即码值升序）
     */
    private List<Integer> resolveIncludedStatus(SettingSnapshot setting) {
        boolean countLive = setting.isOnlineTaskCounted();
        List<Integer> included = new ArrayList<>(TaskStatusEnum.values().length);
        for (TaskStatusEnum status : TaskStatusEnum.values()) {
            if (status == TaskStatusEnum.LIVE) {
                if (countLive) {
                    included.add(status.getCode());
                }
                continue;
            }
            if (status.isScheduled()) {
                included.add(status.getCode());
            }
        }
        return included;
    }

    /**
     * 解析并校验统计区间（R-01）：缺参 / 格式错 / {@code S>E} / 跨度 &gt; 366 统一报 {@code 2003}。
     *
     * <p>统一报一个码，是为了让前端「按区间问题」集中提示，不必为四种情况写四套文案。</p>
     *
     * @param dto 区间入参
     * @return {@code [start, end]}
     */
    private LocalDate[] parseRange(CapacityRangeDTO dto) {
        if (dto == null) {
            throw new BizException(ErrorCode.RANGE_INVALID, "统计区间不能为空");
        }
        LocalDate start = parseDate(dto.getStartDate());
        LocalDate end = parseDate(dto.getEndDate());
        if (start.isAfter(end)) {
            throw new BizException(ErrorCode.RANGE_INVALID, "统计区间的开始日期不能晚于结束日期");
        }
        long days = ChronoUnit.DAYS.between(start, end) + 1;
        if (days > MAX_RANGE_DAYS) {
            throw new BizException(ErrorCode.RANGE_INVALID, "统计区间跨度不能超过 " + MAX_RANGE_DAYS + " 天");
        }
        return new LocalDate[]{start, end};
    }

    /**
     * 解析单个日期。
     *
     * @param text 日期文本
     * @return 日期
     */
    private LocalDate parseDate(String text) {
        if (StrUtil.isBlank(text)) {
            throw new BizException(ErrorCode.RANGE_INVALID, "统计区间的开始与结束日期都不能为空");
        }
        try {
            return LocalDate.parse(text.trim(), DATE_PARSER);
        } catch (DateTimeParseException e) {
            throw new BizException(ErrorCode.RANGE_INVALID, "日期格式应为 yyyy-MM-dd：" + text);
        }
    }

    /**
     * 校验趋势月份数（R-13）：{@code 1~12}，越界报 {@code 1001}。
     *
     * @param dto 趋势入参
     * @return 月份数
     */
    private int validateMonths(TrendQueryDTO dto) {
        if (dto == null || dto.getMonths() == null) {
            throw new BizException(ErrorCode.PARAM_INVALID, "月份数不能为空");
        }
        int months = dto.getMonths();
        if (months < MIN_MONTHS || months > MAX_MONTHS) {
            throw new BizException(ErrorCode.PARAM_INVALID,
                    "月份数必须在 " + MIN_MONTHS + "~" + MAX_MONTHS + " 之间");
        }
        return months;
    }

    /**
     * 解析结束月份，缺省取业务时区的当前月。
     *
     * @param text 月份文本，可为空
     * @return 结束月份
     */
    private YearMonth parseEndMonth(String text) {
        if (StrUtil.isBlank(text)) {
            return YearMonth.now(BIZ_ZONE);
        }
        try {
            return YearMonth.parse(text.trim());
        } catch (DateTimeParseException e) {
            throw new BizException(ErrorCode.PARAM_INVALID, "结束月份格式应为 yyyy-MM：" + text);
        }
    }

    /**
     * 一次核算的快照，只读。
     */
    private static final class Snapshot {

        private final CapacityInput input;

        private final CapacityResult result;

        private final List<CapacityPersonVO> persons;

        private final SettingSnapshot setting;

        private final int dayCount;

        private Snapshot(CapacityInput input,
                         CapacityResult result,
                         List<CapacityPersonVO> persons,
                         SettingSnapshot setting,
                         int dayCount) {
            this.input = input;
            this.result = result;
            this.persons = persons;
            this.setting = setting;
            this.dayCount = dayCount;
        }
    }
}
