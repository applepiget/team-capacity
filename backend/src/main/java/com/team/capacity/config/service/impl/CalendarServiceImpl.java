package com.team.capacity.config.service.impl;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import com.team.capacity.auth.context.AuthContext;
import com.team.capacity.common.exception.BizException;
import com.team.capacity.common.exception.ErrorCode;
import com.team.capacity.common.id.IdGenerator;
import com.team.capacity.config.converter.CalendarConverter;
import com.team.capacity.config.domain.WorkdayResolver;
import com.team.capacity.config.dto.CalendarDaySaveDTO;
import com.team.capacity.config.dto.CalendarSaveDTO;
import com.team.capacity.config.entity.CalendarDayEntity;
import com.team.capacity.config.mapper.CalendarDayMapper;
import com.team.capacity.config.service.CalendarService;
import com.team.capacity.config.vo.CalendarDayVO;
import com.team.capacity.config.vo.CalendarExceptionVO;
import com.team.capacity.config.vo.CalendarMonthVO;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 日历实现：只存例外日，整月视图由 {@link WorkdayResolver} 现算铺平。
 *
 * <p>为什么整月视图不用一条 SQL 拼出来：工作日数取决于「默认规则 + 例外」两层合并，
 * 在 SQL 里做这件事要用函数或 case when，既违反数据库红线（禁函数运算），
 * 又把判日口径搬到了第二处实现。这里取 ≤31 行原始例外，在内存里合并，成本可忽略。</p>
 */
@Slf4j
@Service
public class CalendarServiceImpl implements CalendarService {

    /** 单批最大天数：一个月最多 31 天，留一页余量 */
    private static final int MAX_BATCH_DAYS = 62;

    /** 备注最大长度，与列宽一致 */
    private static final int REMARK_MAX_LENGTH = 100;

    /** 年份下限，超出直接拒绝比生成 9999 年的 31 行更合理 */
    private static final int YEAR_MIN = 2000;

    /** 年份上限 */
    private static final int YEAR_MAX = 2100;

    /** 日期格式，严格 yyyy-MM-dd（2026-3-5 视为非法，避免两套格式并存） */
    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ISO_LOCAL_DATE;

    private final CalendarDayMapper calendarDayMapper;

    public CalendarServiceImpl(CalendarDayMapper calendarDayMapper) {
        this.calendarDayMapper = calendarDayMapper;
    }

    @Override
    public CalendarMonthVO monthView(Integer year, Integer month) {
        return buildMonthView(validateYearMonth(year, month));
    }

    @Override
    public List<CalendarExceptionVO> listAllExceptions() {
        List<CalendarDayEntity> rows = calendarDayMapper.selectList(Wrappers.<CalendarDayEntity>lambdaQuery()
                .select(CalendarDayEntity::getCalendarDate, CalendarDayEntity::getDayType, CalendarDayEntity::getRemark)
                .orderByAsc(CalendarDayEntity::getCalendarDate));
        List<CalendarExceptionVO> result = new ArrayList<>(rows.size());
        for (CalendarDayEntity row : rows) {
            result.add(new CalendarExceptionVO(
                    row.getCalendarDate() == null ? null : row.getCalendarDate().format(DATE_FORMATTER),
                    row.getDayType(),
                    row.getRemark()));
        }
        return result;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public CalendarMonthVO save(CalendarSaveDTO saveDTO) {
        YearMonth yearMonth = validateYearMonth(saveDTO.getYear(), saveDTO.getMonth());
        List<CalendarDaySaveDTO> changes = saveDTO.getDays();
        if (CollUtil.isEmpty(changes)) {
            throw new BizException(ErrorCode.PARAM_INVALID, "请至少提交一天");
        }
        if (changes.size() > MAX_BATCH_DAYS) {
            throw new BizException(ErrorCode.PARAM_INVALID, "单次最多提交 " + MAX_BATCH_DAYS + " 天");
        }

        // 先全量校验、再统一写：任一格非法就整批不写，不留半修改的日历
        Map<LocalDate, CalendarDaySaveDTO> parsed = new LinkedHashMap<>();
        for (CalendarDaySaveDTO change : changes) {
            LocalDate date = parseDate(change.getCalendarDate());
            if (!YearMonth.from(date).equals(yearMonth)) {
                throw new BizException(ErrorCode.CALENDAR_INVALID,
                        "日期 " + change.getCalendarDate() + " 不属于 " + yearMonth.getYear() + " 年 " + yearMonth.getMonthValue() + " 月");
            }
            if (parsed.put(date, change) != null) {
                throw new BizException(ErrorCode.CALENDAR_INVALID, "同一批提交了重复日期：" + change.getCalendarDate());
            }
            normalizeDayType(change.getDayType());
            normalizeRemark(change.getRemark());
        }

        for (Map.Entry<LocalDate, CalendarDaySaveDTO> entry : parsed.entrySet()) {
            applyChange(entry.getKey(), normalizeDayType(entry.getValue().getDayType()),
                    normalizeRemark(entry.getValue().getRemark()));
        }
        log.info("保存工作日历，operator={}, yearMonth={}, 变更 {} 天", AuthContext.currentUserId(), yearMonth, parsed.size());
        return buildMonthView(yearMonth);
    }

    /**
     * 应用单日变更：0 删例外、1/2 upsert。
     *
     * <p>先查后写而不是 {@code INSERT ... ON DUPLICATE KEY UPDATE}：
     * 项目禁止在 SQL 里做函数/表达式运算，upsert 的更新列要靠 {@code VALUES()} 传参，
     * 属于数据库方言；单批 ≤62 行，多一次查询的代价可忽略，换来的是可读与可测。</p>
     */
    private void applyChange(LocalDate date, int dayType, String remark) {
        CalendarDayEntity existing = selectByDate(date);
        if (dayType == WorkdayResolver.DAY_TYPE_DEFAULT) {
            if (existing != null) {
                calendarDayMapper.deleteById(existing.getId());
            }
            return;
        }
        LocalDateTime now = LocalDateTime.now();
        String operator = AuthContext.currentUserId();
        if (existing != null) {
            existing.setDayType(dayType);
            existing.setRemark(remark);
            existing.setUpdatedAt(now);
            existing.setUpdatedBy(operator);
            calendarDayMapper.updateById(existing);
            return;
        }
        CalendarDayEntity created = new CalendarDayEntity();
        created.setId(IdGenerator.nextId());
        created.setCalendarDate(date);
        created.setDayType(dayType);
        created.setRemark(remark);
        created.setCreatedAt(now);
        created.setUpdatedAt(now);
        created.setCreatedBy(operator);
        created.setUpdatedBy(operator);
        try {
            calendarDayMapper.insert(created);
        } catch (DuplicateKeyException e) {
            // 并发下同一天已被插入：改走更新，避免把正常的并发场景报成 1004
            CalendarDayEntity raced = selectByDate(date);
            if (raced == null) {
                throw new BizException(ErrorCode.CALENDAR_INVALID, "日历保存冲突，请重试");
            }
            raced.setDayType(dayType);
            raced.setRemark(remark);
            raced.setUpdatedAt(now);
            raced.setUpdatedBy(operator);
            calendarDayMapper.updateById(raced);
        }
    }

    /**
     * 组装整月视图：整月铺平，一天一行，工作日数当场统计。
     *
     * @param yearMonth 年月
     * @return 整月视图
     */
    private CalendarMonthVO buildMonthView(YearMonth yearMonth) {
        LocalDate monthStart = yearMonth.atDay(1);
        LocalDate monthEnd = yearMonth.atEndOfMonth();
        List<CalendarDayEntity> exceptions = calendarDayMapper.selectList(Wrappers.<CalendarDayEntity>lambdaQuery()
                .between(CalendarDayEntity::getCalendarDate, monthStart, monthEnd)
                .orderByAsc(CalendarDayEntity::getCalendarDate));

        Map<LocalDate, CalendarDayEntity> exceptionMap = new HashMap<>(exceptions.size() * 2);
        Map<LocalDate, Integer> exceptionTypes = new HashMap<>(exceptions.size() * 2);
        for (CalendarDayEntity exception : exceptions) {
            exceptionMap.put(exception.getCalendarDate(), exception);
            exceptionTypes.put(exception.getCalendarDate(), exception.getDayType());
        }

        List<CalendarDayVO> days = new ArrayList<>(yearMonth.lengthOfMonth());
        int workdayCount = 0;
        for (LocalDate cursor = monthStart; !cursor.isAfter(monthEnd); cursor = cursor.plusDays(1)) {
            boolean workday = WorkdayResolver.isWorkday(cursor, exceptionTypes);
            if (workday) {
                workdayCount++;
            }
            days.add(CalendarConverter.toDayVO(cursor, exceptionMap.get(cursor), workday));
        }
        return new CalendarMonthVO(yearMonth.getYear(), yearMonth.getMonthValue(),
                workdayCount, days.size() - workdayCount, days);
    }

    private CalendarDayEntity selectByDate(LocalDate date) {
        return calendarDayMapper.selectOne(Wrappers.<CalendarDayEntity>lambdaQuery()
                .eq(CalendarDayEntity::getCalendarDate, date)
                .last("LIMIT 1"));
    }

    private YearMonth validateYearMonth(Integer year, Integer month) {
        if (year == null || month == null) {
            throw new BizException(ErrorCode.PARAM_INVALID, "年份与月份都不能为空");
        }
        if (year < YEAR_MIN || year > YEAR_MAX) {
            throw new BizException(ErrorCode.PARAM_INVALID, "年份需在 " + YEAR_MIN + " ~ " + YEAR_MAX + " 之间");
        }
        if (month < 1 || month > 12) {
            throw new BizException(ErrorCode.PARAM_INVALID, "月份需在 1 ~ 12 之间");
        }
        return YearMonth.of(year, month);
    }

    private LocalDate parseDate(String rawDate) {
        String text = StrUtil.trim(rawDate);
        if (StrUtil.isBlank(text)) {
            throw new BizException(ErrorCode.CALENDAR_INVALID, "日期不能为空");
        }
        try {
            return LocalDate.parse(text, DATE_FORMATTER);
        } catch (DateTimeParseException e) {
            // 2026-02-30 / 2026-03-32 都在这里被拦下：LocalDate 的严格解析不接受溢出的日
            throw new BizException(ErrorCode.CALENDAR_INVALID, "日期不存在或格式不合法：" + text);
        }
    }

    private int normalizeDayType(Integer rawDayType) {
        if (rawDayType == null) {
            throw new BizException(ErrorCode.PARAM_INVALID, "日历类型不能为空");
        }
        if (rawDayType != WorkdayResolver.DAY_TYPE_DEFAULT
                && rawDayType != WorkdayResolver.DAY_TYPE_WORK
                && rawDayType != WorkdayResolver.DAY_TYPE_REST) {
            throw new BizException(ErrorCode.PARAM_INVALID, "日历类型不合法：只能是 0（回到默认）、1（工作）、2（休息）");
        }
        return rawDayType;
    }

    private String normalizeRemark(String rawRemark) {
        String remark = StrUtil.trim(rawRemark);
        if (StrUtil.isBlank(remark)) {
            return null;
        }
        if (remark.length() > REMARK_MAX_LENGTH) {
            throw new BizException(ErrorCode.PARAM_INVALID, "备注不能超过" + REMARK_MAX_LENGTH + "个字符");
        }
        return remark;
    }
}
