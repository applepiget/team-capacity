package com.team.capacity.line.service;

import com.team.capacity.line.dto.SettingSaveDTO;
import com.team.capacity.line.entity.LineSettingEntity;
import com.team.capacity.line.vo.SettingVO;

import java.util.List;

/**
 * 条线年度评分与排名规则服务（配置按自然年独立保存）。
 */
public interface LineSettingService {

    /**
     * 解析年度参数（缺省当前年；仅允许系统起始年至当前年）。
     *
     * @param yearRaw 年度入参（可空）
     * @return 有效年度
     */
    int parseYear(Integer yearRaw);

    /**
     * 取该年度配置实体；当前年度首次读取时按「上一年度 → 默认值」初始化并落库。
     *
     * @param year 有效年度
     * @return 配置实体（非 null）
     */
    LineSettingEntity getEntity(int year);

    /**
     * 读取年度配置视图。
     *
     * @param yearRaw 年度入参（可空）
     * @return 配置视图
     */
    SettingVO get(Integer yearRaw);

    /**
     * 保存当前年度配置（仅系统管理员；历史年度只读）。
     *
     * @param dto 配置入参
     * @return 保存后的配置视图
     */
    SettingVO save(SettingSaveDTO dto);

    /**
     * 把配置实体转成视图（含公式/规则摘要/可选年度/只读标识）。
     *
     * @param entity 配置实体
     * @return 配置视图
     */
    SettingVO toVO(LineSettingEntity entity);

    /**
     * 可选年度：当前年度、系统起始年度及有数据/配置的年度（倒序）。
     *
     * @return 年度列表
     */
    List<Integer> availableYears();
}
