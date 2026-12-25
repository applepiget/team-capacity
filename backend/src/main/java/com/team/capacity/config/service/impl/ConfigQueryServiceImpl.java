package com.team.capacity.config.service.impl;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.team.capacity.common.exception.BizException;
import com.team.capacity.common.exception.ErrorCode;
import com.team.capacity.config.domain.SettingSnapshot;
import com.team.capacity.config.domain.WorkdayResolver;
import com.team.capacity.config.entity.CalendarDayEntity;
import com.team.capacity.config.mapper.CalendarDayMapper;
import com.team.capacity.config.service.ConfigQueryService;
import com.team.capacity.config.service.SettingWriteService;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 配置查询实现：参数快照取自写服务（含懒初始化），区间工作日数本类现算。
 *
 * <p>{@code countWorkdays} 只查区间内的例外行（≤366 行），再交给纯函数循环判定。
 * 不建工作日汇总表的原因见方案 §3.4：汇总表需要刷新时机，日历改了汇总没刷时，
 * 产能数字会凭空多算，而这种错<b>不报错、只能靠人对账发现</b>。</p>
 */
@Service
public class ConfigQueryServiceImpl implements ConfigQueryService {

    private final SettingWriteService settingWriteService;

    private final CalendarDayMapper calendarDayMapper;

    public ConfigQueryServiceImpl(SettingWriteService settingWriteService,
                                  CalendarDayMapper calendarDayMapper) {
        this.settingWriteService = settingWriteService;
        this.calendarDayMapper = calendarDayMapper;
    }

    @Override
    public SettingSnapshot current() {
        return settingWriteService.ensureInitialized();
    }

    @Override
    public int countWorkdays(LocalDate start, LocalDate end) {
        if (start == null || end == null) {
            throw new BizException(ErrorCode.PARAM_INVALID, "统计区间的开始与结束日期都不能为空");
        }
        if (end.isBefore(start)) {
            throw new BizException(ErrorCode.RANGE_INVALID, "统计区间不合法：结束日期不能早于开始日期");
        }
        Map<LocalDate, Integer> exceptionTypes = loadExceptionTypes(start, end);
        return WorkdayResolver.countWorkdays(start, end, exceptionTypes);
    }

    /**
     * 取区间内的例外日，只查两列（日期 + 类型）。
     *
     * @param start 区间开始
     * @param end   区间结束
     * @return key=日期，value=例外类型
     */
    private Map<LocalDate, Integer> loadExceptionTypes(LocalDate start, LocalDate end) {
        List<CalendarDayEntity> rows = calendarDayMapper.selectList(Wrappers.<CalendarDayEntity>lambdaQuery()
                .select(CalendarDayEntity::getCalendarDate, CalendarDayEntity::getDayType)
                .between(CalendarDayEntity::getCalendarDate, start, end));
        Map<LocalDate, Integer> exceptionTypes = new HashMap<>(rows.size() * 2);
        for (CalendarDayEntity row : rows) {
            exceptionTypes.put(row.getCalendarDate(), row.getDayType());
        }
        return exceptionTypes;
    }
}
