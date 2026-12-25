package com.team.capacity.capacity.controller;

import com.team.capacity.auth.annotation.RequirePermission;
import com.team.capacity.auth.constant.PermissionCodes;
import com.team.capacity.capacity.dto.CapacityRangeDTO;
import com.team.capacity.capacity.dto.TrendQueryDTO;
import com.team.capacity.capacity.service.CapacityService;
import com.team.capacity.capacity.vo.CapacitySummaryVO;
import com.team.capacity.capacity.vo.PersonLoadVO;
import com.team.capacity.capacity.vo.TrendVO;
import com.team.capacity.common.api.Result;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.validation.Valid;

/**
 * 产能入口：3 条 POST，全部零表实时计算。
 *
 * <p>权限按 PRD 收敛，不按「方便」收敛：</p>
 * <ul>
 *   <li>{@code summary}：登录即可 —— {@code /capacity} 页要在标题区展示
 *       「按系数 1.2 计算」，隐藏系数会让系统管理员看到的数字无从解释；</li>
 *   <li>{@code personLoad} / {@code trend}：<b>仅系统管理员</b> —— PRD §9、§12 明确「面向系统管理员」，
 *       人员负载是绩效敏感信息（谁闲着、谁超载 265%），不能让全员围观。</li>
 * </ul>
 *
 * <p>控制器里<b>不做任何计算与默认值处理</b>：日期解析、区间校验、月份越界都在 Service，
 * 这样同一套规则对内部调用也生效（趋势就是个内部循环调用）。</p>
 */
@RestController
@RequestMapping("/udp-aplt/team/capacity")
public class CapacityController {

    private final CapacityService capacityService;

    public CapacityController(CapacityService capacityService) {
        this.capacityService = capacityService;
    }

    /**
     * 区间产能对比与预警（API-13）。
     *
     * @param rangeDTO 区间入参
     * @return 五个数值 + 任务明细
     */
    @RequirePermission(PermissionCodes.CAPACITY_VIEW)
    @PostMapping("/summary")
    public Result<CapacitySummaryVO> summary(@RequestBody(required = false) CapacityRangeDTO rangeDTO) {
        return Result.ok(capacityService.summary(rangeDTO));
    }

    /**
     * 人员负载（API-15），仅系统管理员。
     *
     * @param rangeDTO 区间入参
     * @return 覆盖全部计产能人员的负载行
     */
    @RequirePermission(PermissionCodes.CAPACITY_LOAD_VIEW)
    @PostMapping("/personLoad")
    public Result<PersonLoadVO> personLoad(@RequestBody(required = false) CapacityRangeDTO rangeDTO) {
        return Result.ok(capacityService.personLoad(rangeDTO));
    }

    /**
     * 月度产能趋势（API-14），仅系统管理员。
     *
     * <p>请求体用 {@code @Valid}：{@code months} 必填且 {@code @NotNull}，
     * 缺失时由全局处理器统一转 {@code 1001}；越界（&lt;1 或 &gt;12）由 Service 判 {@code 1001}。</p>
     *
     * @param queryDTO 趋势入参
     * @return 长度等于 {@code months} 的趋势点
     */
    @RequirePermission(PermissionCodes.CAPACITY_TREND_VIEW)
    @PostMapping("/trend")
    public Result<TrendVO> trend(@Valid @RequestBody(required = false) TrendQueryDTO queryDTO) {
        return Result.ok(capacityService.trend(queryDTO));
    }
}
