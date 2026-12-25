package com.team.capacity.config.service;

import com.team.capacity.config.domain.SettingSnapshot;

import java.time.LocalDate;

/**
 * 配置查询服务：<b>对 M-02 / M-03 / M-06 发布的唯一取数口</b>。
 *
 * <p>其他模块不得直读 {@code team_setting} / {@code team_calendar_day}，
 * 也不得自行判断「某天是不是工作日」。两件事都只在这里发生：</p>
 * <ul>
 *   <li>{@link #current()} —— 参数快照（系数、已投产开关、临近天数）</li>
 *   <li>{@link #countWorkdays} —— 区间工作日数（判日的唯一实现）</li>
 * </ul>
 */
public interface ConfigQueryService {

    /**
     * 取当前配置快照；库中无配置行时按默认值懒初始化并回写。
     *
     * <p><b>不缓存</b>：参数变更必须即时生效（方案 R-12），缓存会引入「何时失效」这个必答问题。</p>
     *
     * @return 配置快照，永不为 null
     */
    SettingSnapshot current();

    /**
     * 区间工作日数，左闭右闭。
     *
     * @param start 开始日期（含）
     * @param end   结束日期（含）
     * @return 工作日数
     * @throws com.team.capacity.common.exception.BizException 日期为空 {@code 1001}；区间倒置 {@code 2003}
     */
    int countWorkdays(LocalDate start, LocalDate end);
}
