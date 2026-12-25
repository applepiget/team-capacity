package com.team.capacity.capacity.service;

import com.team.capacity.capacity.dto.CapacityRangeDTO;
import com.team.capacity.capacity.dto.TrendQueryDTO;
import com.team.capacity.capacity.vo.CapacitySummaryVO;
import com.team.capacity.capacity.vo.PersonLoadVO;
import com.team.capacity.capacity.vo.TrendVO;

/**
 * 产能核算服务：<b>只做取数编排与组装，不含任何公式</b>。
 *
 * <p>公式一律在 {@code CapacityCalculator}（纯函数）。这条边界不是洁癖：
 * 三个接口算的是同一件事，如果编排层里散落一句 {@code workload.divide(...)}，
 * 三个接口就有三份实现，迟早算出三个数，而且没有测试会失败。</p>
 *
 * <p>本模块<b>零表</b>（PRD §10 / ADR-011）：每次调用都实时算，不落库、不预聚合、不缓存。
 * 参数变更必须即时生效（R-12），缓存会引入「何时失效」这个必答问题。</p>
 */
public interface CapacityService {

    /**
     * 区间产能对比与预警（API-13）。
     *
     * @param dto 区间入参
     * @return 五个数值 + 明细
     * @throws com.team.capacity.common.exception.BizException 区间非法 {@code 2003}
     */
    CapacitySummaryVO summary(CapacityRangeDTO dto);

    /**
     * 人员负载（API-15），仅系统管理员。
     *
     * @param dto 区间入参
     * @return 覆盖全部计产能人员的负载行
     * @throws com.team.capacity.common.exception.BizException 区间非法 {@code 2003}
     */
    PersonLoadVO personLoad(CapacityRangeDTO dto);

    /**
     * 月度趋势（API-14），仅系统管理员。
     *
     * @param dto 趋势入参
     * @return 长度严格等于 {@code months} 的趋势点
     * @throws com.team.capacity.common.exception.BizException {@code months} 越界 {@code 1001}
     */
    TrendVO trend(TrendQueryDTO dto);
}
