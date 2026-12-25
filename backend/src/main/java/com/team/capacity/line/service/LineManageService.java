package com.team.capacity.line.service;

import com.team.capacity.line.dto.LineCreateDTO;
import com.team.capacity.line.dto.LineIdDTO;
import com.team.capacity.line.dto.LineUpdateDTO;
import com.team.capacity.line.vo.LineCreateVO;

/**
 * 条线（评价维度）维护服务：仅系统管理员可增改删。
 */
public interface LineManageService {

    /**
     * 新增维度（自动对全部参评成员生效，初始 0 分）。
     *
     * @param dto 入参
     * @return 新维度 ID
     */
    LineCreateVO create(LineCreateDTO dto);

    /**
     * 编辑维度名称、负责人与说明；负责人变更即时生效。
     *
     * @param dto 入参
     */
    void update(LineUpdateDTO dto);

    /**
     * 逻辑删除维度（幂等；退出删除当年及以后年度统计，历史年度保留）。
     *
     * @param dto 入参
     */
    void delete(LineIdDTO dto);
}
