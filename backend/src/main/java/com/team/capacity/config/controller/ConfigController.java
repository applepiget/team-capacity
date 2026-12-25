package com.team.capacity.config.controller;

import com.team.capacity.auth.annotation.RequirePermission;
import com.team.capacity.auth.constant.PermissionCodes;
import com.team.capacity.common.api.Result;
import com.team.capacity.common.exception.BizException;
import com.team.capacity.common.exception.ErrorCode;
import com.team.capacity.config.converter.SettingConverter;
import com.team.capacity.config.dto.CalendarQueryDTO;
import com.team.capacity.config.dto.CalendarSaveDTO;
import com.team.capacity.config.dto.SettingSaveDTO;
import com.team.capacity.config.service.CalendarService;
import com.team.capacity.config.service.ConfigQueryService;
import com.team.capacity.config.service.SettingWriteService;
import com.team.capacity.config.vo.CalendarMonthVO;
import com.team.capacity.config.vo.SettingVO;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.validation.Valid;

/**
 * 配置入口：全部 POST。
 *
 * <p>读接口（{@code get} / {@code calendarList}）不加 RequirePermission：
 * 登录用户都能看当前系数与日历 —— {@code /capacity} 页要在标题区标明
 * 「按系数 1.2 计算」，否则系统管理员看到的数字无从解释，隐藏系数只会让人去猜。
 * 写接口严格限系统管理员。</p>
 */
@RestController
@RequestMapping("/udp-aplt/team/config")
public class ConfigController {

    private final ConfigQueryService configQueryService;

    private final SettingWriteService settingWriteService;

    private final CalendarService calendarService;

    public ConfigController(ConfigQueryService configQueryService,
                            SettingWriteService settingWriteService,
                            CalendarService calendarService) {
        this.configQueryService = configQueryService;
        this.settingWriteService = settingWriteService;
        this.calendarService = calendarService;
    }

    /**
     * 读取配置（API-16）。库中无配置行时服务内按默认值懒初始化并回写。
     *
     * @return 配置视图
     */
    @RequirePermission(PermissionCodes.LOGIN)
    @PostMapping("/get")
    public Result<SettingVO> get() {
        return Result.ok(SettingConverter.toVO(configQueryService.current()));
    }

    /**
     * 保存配置（API-17）。整体覆盖，返回保存后的最新值。
     *
     * @param saveDTO 保存入参
     * @return 保存后的配置视图
     */
    @RequirePermission(PermissionCodes.CONFIG_MANAGE)
    @PostMapping("/save")
    public Result<SettingVO> save(@Valid @RequestBody SettingSaveDTO saveDTO) {
        return Result.ok(SettingConverter.toVO(settingWriteService.save(saveDTO)));
    }

    /**
     * 按年月读整月日历（API-20）。
     *
     * @param query 年月
     * @return 整月视图
     */
    @RequirePermission(PermissionCodes.LOGIN)
    @PostMapping("/calendarList")
    public Result<CalendarMonthVO> calendarList(@Valid @RequestBody(required = false) CalendarQueryDTO query) {
        if (query == null) {
            // 缺整个请求体时 @Valid 不生效，这里显式兜住，避免 NPE 变成 5001
            throw new BizException(ErrorCode.PARAM_INVALID, "年份与月份都不能为空");
        }
        return Result.ok(calendarService.monthView(query.getYear(), query.getMonth()));
    }

    /**
     * 批量保存日历例外日（API-21）。只提交变更格，返回保存后的整月视图。
     *
     * @param saveDTO 保存入参
     * @return 保存后的整月视图
     */
    @RequirePermission(PermissionCodes.CONFIG_MANAGE)
    @PostMapping("/calendarSave")
    public Result<CalendarMonthVO> calendarSave(@Valid @RequestBody CalendarSaveDTO saveDTO) {
        return Result.ok(calendarService.save(saveDTO));
    }
}
