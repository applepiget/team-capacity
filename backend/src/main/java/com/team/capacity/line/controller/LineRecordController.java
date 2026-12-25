package com.team.capacity.line.controller;

import com.team.capacity.auth.annotation.RequirePermission;
import com.team.capacity.auth.constant.PermissionCodes;
import com.team.capacity.common.api.PageResult;
import com.team.capacity.common.api.Result;
import com.team.capacity.line.dto.EvaluationCreateDTO;
import com.team.capacity.line.dto.EvaluationListQueryDTO;
import com.team.capacity.line.dto.EvaluationOverviewQueryDTO;
import com.team.capacity.line.dto.EvaluationRankSaveDTO;
import com.team.capacity.line.dto.ScoreCreateDTO;
import com.team.capacity.line.dto.ScoreListQueryDTO;
import com.team.capacity.line.dto.ScoreRevokeDTO;
import com.team.capacity.line.service.LineEvaluationService;
import com.team.capacity.line.service.LineScoreService;
import com.team.capacity.line.vo.EvaluationOverviewVO;
import com.team.capacity.line.vo.EvaluationVO;
import com.team.capacity.line.vo.ScoreRecordVO;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.validation.Valid;

/**
 * 条线记录中心（主观评价 / 加减分记录）：按角色数据范围查看，写操作按身份校验。
 */
@RestController
@RequestMapping("/udp-aplt/team/line")
public class LineRecordController {

    private final LineEvaluationService evaluationService;

    private final LineScoreService scoreService;

    public LineRecordController(LineEvaluationService evaluationService, LineScoreService scoreService) {
        this.evaluationService = evaluationService;
        this.scoreService = scoreService;
    }

    /**
     * 主观评价成员总览（仅管理员/团队负责人）：全部参评成员 + 当前周期主观分与评价入口。
     *
     * @param dto 年度与周期
     * @return 成员评价总览
     */
    @RequirePermission(PermissionCodes.LINE_RECORD_VIEW)
    @PostMapping("/evaluationOverview")
    public Result<EvaluationOverviewVO> evaluationOverview(@RequestBody(required = false) EvaluationOverviewQueryDTO dto) {
        return Result.ok(evaluationService.overview(dto == null ? new EvaluationOverviewQueryDTO() : dto));
    }

    /**
     * 主观评价记录列表（仅管理员/团队负责人）。
     *
     * @param dto 查询条件
     * @return 分页结果
     */
    @RequirePermission(PermissionCodes.LINE_RECORD_VIEW)
    @PostMapping("/evaluationList")
    public Result<PageResult<EvaluationVO>> evaluationList(@RequestBody(required = false) EvaluationListQueryDTO dto) {
        return Result.ok(evaluationService.list(dto == null ? new EvaluationListQueryDTO() : dto));
    }

    /**
     * 提交主观评价（团队负责人或系统管理员；按评价时间归属当前周期）。
     *
     * @param dto 评价入参
     * @return 新增记录
     */
    @RequirePermission(PermissionCodes.LINE_EVALUATE)
    @PostMapping("/evaluationCreate")
    public Result<EvaluationVO> evaluationCreate(@Valid @RequestBody EvaluationCreateDTO dto) {
        return Result.ok(evaluationService.create(dto));
    }

    /**
     * 保存当前周期主观评价成员排名（仅管理员/团队负责人；允许并列名次）。
     *
     * @param dto 年度、周期与全部参评成员名次
     * @return 空
     */
    @RequirePermission(PermissionCodes.LINE_EVALUATE)
    @PostMapping("/evaluationRankSave")
    public Result<Void> evaluationRankSave(@RequestBody EvaluationRankSaveDTO dto) {
        evaluationService.saveRanks(dto);
        return Result.ok();
    }

    /**
     * 加减分记录列表。
     *
     * @param dto 查询条件
     * @return 分页结果
     */
    @RequirePermission(PermissionCodes.LINE_RECORD_VIEW)
    @PostMapping("/scoreRecordList")
    public Result<PageResult<ScoreRecordVO>> scoreRecordList(@RequestBody(required = false) ScoreListQueryDTO dto) {
        return Result.ok(scoreService.list(dto == null ? new ScoreListQueryDTO() : dto));
    }

    /**
     * 新增加减分（仅该维度合格负责人）。
     *
     * @param dto 入参
     * @return 新增记录
     */
    @RequirePermission(PermissionCodes.LINE_SCORE)
    @PostMapping("/scoreRecordCreate")
    public Result<ScoreRecordVO> scoreRecordCreate(@Valid @RequestBody ScoreCreateDTO dto) {
        return Result.ok(scoreService.create(dto));
    }

    /**
     * 撤销加减分记录（仅当前年度有效记录）。
     *
     * @param dto 入参
     * @return 空
     */
    @RequirePermission(PermissionCodes.LINE_SCORE)
    @PostMapping("/scoreRecordRevoke")
    public Result<Void> scoreRecordRevoke(@Valid @RequestBody ScoreRevokeDTO dto) {
        scoreService.revoke(dto);
        return Result.ok();
    }
}
