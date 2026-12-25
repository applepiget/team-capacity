package com.team.capacity.config.service;

import com.team.capacity.config.dto.CalendarSaveDTO;
import com.team.capacity.config.vo.CalendarExceptionVO;
import com.team.capacity.config.vo.CalendarMonthVO;

import java.util.List;

/**
 * 日历服务：按年月读整月视图、批量写例外日。
 *
 * <p>读接口返回的是<b>整月铺平</b>的判定结果（一天一行），不是例外行列表；
 * 写接口的返回同样是整月视图，前端保存后直接替换网格，不发第二次请求。</p>
 */
public interface CalendarService {

    /**
     * 按年月读整月日历视图。
     *
     * @param year  年
     * @param month 月
     * @return 整月视图，{@code days} 共当月天数条
     * @throws com.team.capacity.common.exception.BizException 年月缺失或越界 {@code 1001}
     */
    CalendarMonthVO monthView(Integer year, Integer month);

    /**
     * 批量保存例外日变更，整批单事务，任一校验失败则整批不写。
     *
     * @param saveDTO 保存入参，只应包含<b>变更格</b>
     * @return 保存后的整月视图
     * @throws com.team.capacity.common.exception.BizException 入参不合法 {@code 1001}；
     *                                                        日期非法/越界/同批重复 {@code 2005}
     */
    CalendarMonthVO save(CalendarSaveDTO saveDTO);

    /**
     * 全量例外日（M-06 备份用），按日期升序。
     *
     * <p>为什么不复用 {@link #monthView}：备份要的是「所有例外行」，
     * 而整月视图是按月铺平 30/31 天的判定结果，逐月调用会把一年的日历拆成 12 次查询
     * 再拼回来，还要在调用方过滤掉没有例外的日子。</p>
     *
     * @return 例外行列表，无数据返回空列表（不返回 null）
     */
    List<CalendarExceptionVO> listAllExceptions();
}
