package com.team.capacity.line.service;

import com.team.capacity.common.api.PageResult;
import com.team.capacity.line.dto.ScoreCreateDTO;
import com.team.capacity.line.dto.ScoreListQueryDTO;
import com.team.capacity.line.dto.ScoreRevokeDTO;
import com.team.capacity.line.vo.ScoreRecordVO;

/**
 * 条线加减分服务：仅该维度合格负责人可提交；仅当前年度有效记录可撤销。
 */
public interface LineScoreService {

    /**
     * 按角色数据范围分页查询加减分记录。
     *
     * @param dto 查询条件
     * @return 分页结果
     */
    PageResult<ScoreRecordVO> list(ScoreListQueryDTO dto);

    /**
     * 新增减分（含本人加分；证明选填，可传文字与图片）。
     *
     * @param dto 入参
     * @return 新增记录
     */
    ScoreRecordVO create(ScoreCreateDTO dto);

    /**
     * 逻辑撤销当前年度有效记录（保留原记录与撤销信息）。
     *
     * @param dto 入参
     */
    void revoke(ScoreRevokeDTO dto);
}
