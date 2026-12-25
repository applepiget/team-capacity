package com.team.capacity.line.service;

import com.team.capacity.line.dto.LinePerfQueryDTO;
import com.team.capacity.line.dto.LinePerfSaveDTO;
import com.team.capacity.line.vo.LinePerfVO;

/**
 * 条线绩效指标与积分规则服务（按条线 + 年度配置，仅作展示与人工加减分参考）。
 */
public interface LinePerfService {

    /**
     * 读取条线在某年度的绩效指标与积分规则（全部登录用户可查看）。
     *
     * @param dto 条线 ID 与年度（可空，缺省当前年）
     * @return 配置视图（未配置时为空列表，非 null）
     */
    LinePerfVO get(LinePerfQueryDTO dto);

    /**
     * 按已校验年度读取配置（供条线总览内嵌使用，不重复解析年度、不校验登录）。
     *
     * @param year   有效年度
     * @param lineId 条线 ID
     * @return 配置视图（非 null）
     */
    LinePerfVO getByYear(int year, String lineId);

    /**
     * 保存当前年度条线绩效指标与积分规则（仅系统管理员；整体覆盖，历史年度只读）。
     *
     * @param dto 保存入参
     * @return 保存后的配置视图
     */
    LinePerfVO save(LinePerfSaveDTO dto);
}
