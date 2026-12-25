package com.team.capacity.line.service;

import com.team.capacity.common.api.PageResult;
import com.team.capacity.line.dto.EvaluationCreateDTO;
import com.team.capacity.line.dto.EvaluationListQueryDTO;
import com.team.capacity.line.dto.EvaluationOverviewQueryDTO;
import com.team.capacity.line.dto.EvaluationRankSaveDTO;
import com.team.capacity.line.vo.EvaluationOverviewVO;
import com.team.capacity.line.vo.EvaluationVO;

/**
 * 条线主观评价服务：仅团队负责人或系统管理员可查看与提交；记录只增不改不删。
 */
public interface LineEvaluationService {

    /**
     * 按周期查询全部参评成员当前主观分与评价入口（仅管理员/团队负责人）。
     *
     * @param dto 年度与周期
     * @return 成员评价总览
     */
    EvaluationOverviewVO overview(EvaluationOverviewQueryDTO dto);

    /**
     * 按角色数据范围分页查询评价记录（支持年度/季度/月度周期过滤）。
     *
     * @param dto 查询条件
     * @return 分页结果
     */
    PageResult<EvaluationVO> list(EvaluationListQueryDTO dto);

    /**
     * 提交主观评价（服务端生成时间与年度）。
     *
     * @param dto 评价入参
     * @return 新增记录
     */
    EvaluationVO create(EvaluationCreateDTO dto);

    /**
     * 保存当前周期主观评价成员排名（仅系统管理员或团队负责人；整体覆盖，允许并列名次）。
     *
     * @param dto 年度、周期与全部参评成员名次
     */
    void saveRanks(EvaluationRankSaveDTO dto);
}
