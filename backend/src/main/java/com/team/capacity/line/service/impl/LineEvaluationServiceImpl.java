package com.team.capacity.line.service.impl;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.team.capacity.auth.context.AuthUser;
import com.team.capacity.common.api.PageResult;
import com.team.capacity.common.exception.BizException;
import com.team.capacity.common.exception.ErrorCode;
import com.team.capacity.common.id.IdGenerator;
import com.team.capacity.line.dto.EvaluationCreateDTO;
import com.team.capacity.line.dto.EvaluationListQueryDTO;
import com.team.capacity.line.dto.EvaluationOverviewQueryDTO;
import com.team.capacity.line.dto.EvaluationRankSaveDTO;
import com.team.capacity.line.entity.LineEvalRankEntity;
import com.team.capacity.line.entity.LineEvaluationEntity;
import com.team.capacity.line.mapper.LineEvalRankMapper;
import com.team.capacity.line.mapper.LineEvaluationMapper;
import com.team.capacity.line.service.LineEvaluationService;
import com.team.capacity.line.service.LineSettingService;
import com.team.capacity.line.support.LineAccessSupport;
import com.team.capacity.line.support.LineCalculator;
import com.team.capacity.line.support.LineConstants;
import com.team.capacity.line.support.LinePeriod;
import com.team.capacity.line.support.LineQuerySupport;
import com.team.capacity.line.vo.EvaluationMemberVO;
import com.team.capacity.line.vo.EvaluationOverviewVO;
import com.team.capacity.line.vo.EvaluationVO;
import com.team.capacity.person.vo.PersonBriefVO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 主观评价实现：仅团队负责人或系统管理员可查看与提交；记录只增不改不删。
 *
 * <p>周期口径：评价按评价时间归属到月/季/年；同一周期内最新一条为该成员当前主观分。</p>
 */
@Slf4j
@Service
public class LineEvaluationServiceImpl implements LineEvaluationService {

    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern(LineConstants.TIME_PATTERN);

    private final LineEvaluationMapper evaluationMapper;

    private final LineEvalRankMapper rankMapper;

    private final LineSettingService settingService;

    private final LineAccessSupport accessSupport;

    private final LineQuerySupport querySupport;

    private final LineCalculator calculator;

    public LineEvaluationServiceImpl(LineEvaluationMapper evaluationMapper, LineEvalRankMapper rankMapper,
                                     LineSettingService settingService, LineAccessSupport accessSupport,
                                     LineQuerySupport querySupport, LineCalculator calculator) {
        this.evaluationMapper = evaluationMapper;
        this.rankMapper = rankMapper;
        this.settingService = settingService;
        this.accessSupport = accessSupport;
        this.querySupport = querySupport;
        this.calculator = calculator;
    }

    @Override
    public EvaluationOverviewVO overview(EvaluationOverviewQueryDTO dto) {
        AuthUser user = accessSupport.requireLogin();
        if (!accessSupport.isManager(user) && !accessSupport.isTeamLeader(user)) {
            throw new BizException(ErrorCode.NO_PERMISSION, "仅系统管理员或团队负责人可查看主观评价");
        }
        EvaluationOverviewQueryDTO q = dto == null ? new EvaluationOverviewQueryDTO() : dto;
        int currentYear = LocalDate.now().getYear();
        int year = settingService.parseYear(q.getYear());
        LinePeriod period = LinePeriod.resolve(year, q.getPeriodType(), q.getPeriodNo());
        List<PersonBriefVO> participants = accessSupport.participants();
        List<LineEvaluationEntity> evaluations = evaluationsOf(period);
        Map<String, Integer> rankMap = rankMapOf(period);
        Map<String, LineEvaluationEntity> latest = calculator.latestEvaluations(evaluations);
        Map<String, Integer> counts = new HashMap<>();
        for (LineEvaluationEntity e : evaluations) {
            counts.merge(e.getEvaluateePersonId(), 1, Integer::sum);
        }
        boolean readonly = !period.isCurrent();
        String myPersonId = accessSupport.personIdOf(user);
        Map<String, PersonBriefVO> names = querySupport.personMap();

        EvaluationOverviewVO vo = new EvaluationOverviewVO();
        vo.setYear(year);
        vo.setPeriodType(period.getType().getCode());
        vo.setPeriodNo(period.getPeriodNo());
        vo.setPeriodLabel(period.getLabel());
        vo.setCurrentYear(currentYear);
        vo.setReadonly(readonly);
        vo.setSetting(settingService.toVO(settingService.getEntity(year)));

        int evaluated = 0;
        List<EvaluationMemberVO> members = new ArrayList<>(participants.size());
        for (PersonBriefVO p : participants) {
            EvaluationMemberVO row = new EvaluationMemberVO();
            row.setPersonId(p.getPersonId());
            row.setPersonName(p.getPersonName());
            LineEvaluationEntity latestOne = latest.get(p.getPersonId());
            if (latestOne != null) {
                evaluated++;
                row.setScore(latestOne.getScore() == null ? null : latestOne.getScore().setScale(2, RoundingMode.HALF_UP));
                row.setEvaluatedAt(latestOne.getEvaluatedAt() == null ? null : TIME_FMT.format(latestOne.getEvaluatedAt()));
                String evaluatorName = querySupport.nameOf(names, latestOne.getEvaluatorPersonId());
                row.setEvaluatorName(evaluatorName.isEmpty() ? "系统管理员" : evaluatorName);
                row.setRemark(latestOne.getRemark());
            }
            int count = counts.getOrDefault(p.getPersonId(), 0);
            row.setEvaluationCount(count);
            boolean self = myPersonId != null && myPersonId.equals(p.getPersonId());
            row.setSelf(self);
            row.setCanEvaluate(!readonly && !self);
            row.setRankNo(rankMap.get(p.getPersonId()));
            members.add(row);
        }
        // 已保存排名的成员按名次升序在前（同名利并列保持原姓名顺序），未保存的排在最后
        members.sort(Comparator.comparingInt(m -> m.getRankNo() == null ? Integer.MAX_VALUE : m.getRankNo()));
        vo.setMembers(members);
        vo.setParticipantCount(participants.size());
        vo.setEvaluatedCount(evaluated);
        vo.setPendingCount(participants.size() - evaluated);
        return vo;
    }

    @Override
    public PageResult<EvaluationVO> list(EvaluationListQueryDTO dto) {
        AuthUser user = accessSupport.requireLogin();
        EvaluationListQueryDTO query = dto == null ? new EvaluationListQueryDTO() : dto;
        int year = settingService.parseYear(query.getYear());
        LinePeriod period = LinePeriod.resolve(year, query.getPeriodType(), query.getPeriodNo());
        int[] page = querySupport.parsePage(query.getPageNo(), query.getPageSize());
        LocalDateTime start = querySupport.parseTime(query.getStartTime(), "开始时间");
        LocalDateTime end = querySupport.parseTime(query.getEndTime(), "结束时间");
        querySupport.checkRange(start, end);

        if (!accessSupport.isManager(user) && !accessSupport.isTeamLeader(user)) {
            throw new BizException(ErrorCode.NO_PERMISSION, "仅系统管理员或团队负责人可查看主观评价记录");
        }
        List<String> evaluateeIds = querySupport.personIdsByName(query.getEvaluateeName());
        boolean evaluatorAdminOnly = query.getEvaluatorName() != null
                && query.getEvaluatorName().trim().contains("系统管理员");
        List<String> evaluatorIds = evaluatorAdminOnly ? null : querySupport.personIdsByName(query.getEvaluatorName());
        if ((evaluateeIds != null && evaluateeIds.isEmpty()) || (evaluatorIds != null && evaluatorIds.isEmpty())) {
            return querySupport.emptyPage(page[0], page[1]);
        }

        Page<LineEvaluationEntity> pager = new Page<>(page[0], page[1]);
        IPage<LineEvaluationEntity> result = evaluationMapper.selectPage(pager, Wrappers.<LineEvaluationEntity>lambdaQuery()
                .eq(LineEvaluationEntity::getStatYear, year)
                .ge(LineEvaluationEntity::getEvaluatedAt, start != null && start.isAfter(period.getStart()) ? start : period.getStart())
                .lt(LineEvaluationEntity::getEvaluatedAt, period.getEnd())
                .le(end != null, LineEvaluationEntity::getEvaluatedAt, end)
                .in(evaluateeIds != null, LineEvaluationEntity::getEvaluateePersonId, evaluateeIds)
                .isNull(evaluatorAdminOnly, LineEvaluationEntity::getEvaluatorPersonId)
                .in(evaluatorIds != null, LineEvaluationEntity::getEvaluatorPersonId, evaluatorIds)
                .orderByDesc(LineEvaluationEntity::getEvaluatedAt)
                .orderByDesc(LineEvaluationEntity::getCreatedAt)
                .orderByDesc(LineEvaluationEntity::getId));
        Map<String, PersonBriefVO> names = querySupport.personMap();
        List<EvaluationVO> rows = new ArrayList<>(result.getRecords().size());
        for (LineEvaluationEntity e : result.getRecords()) {
            rows.add(toVO(e, names));
        }
        return new PageResult<>(rows, result.getTotal(), page[0], page[1]);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public EvaluationVO create(EvaluationCreateDTO dto) {
        AuthUser user = accessSupport.requireLogin();
        if (!accessSupport.isManager(user) && !accessSupport.isTeamLeader(user)) {
            throw new BizException(ErrorCode.NO_PERMISSION, "仅团队负责人或系统管理员可提交主观评价");
        }
        String evaluatorId = accessSupport.personIdOf(user);
        String evaluateeId = dto.getEvaluateePersonId() == null ? null : dto.getEvaluateePersonId().trim();
        if (evaluateeId == null || evaluateeId.isEmpty()) {
            throw new BizException(ErrorCode.PARAM_INVALID, "请选择被评人");
        }
        if (evaluatorId != null && evaluatorId.equals(evaluateeId)) {
            throw new BizException(ErrorCode.PARAM_INVALID, "不能评价本人");
        }
        Set<String> participantIds = accessSupport.participants().stream()
                .map(PersonBriefVO::getPersonId).collect(Collectors.toSet());
        if (!participantIds.contains(evaluateeId)) {
            throw new BizException(ErrorCode.PARAM_INVALID, "该成员当前不参评");
        }
        BigDecimal score = dto.getScore();
        if (score == null) {
            throw new BizException(ErrorCode.PARAM_INVALID, "请输入分数");
        }
        if (score.scale() > 2) {
            throw new BizException(ErrorCode.PARAM_INVALID, "分数最多保留 2 位小数");
        }
        if (score.compareTo(BigDecimal.ZERO) < 0 || score.compareTo(new BigDecimal("100.00")) > 0) {
            throw new BizException(ErrorCode.PARAM_INVALID, "分数须为 0.00–100.00");
        }
        score = score.setScale(2, RoundingMode.HALF_UP);
        String remark = dto.getRemark() == null ? null : dto.getRemark().trim();
        if (remark != null && remark.length() > 200) {
            throw new BizException(ErrorCode.PARAM_INVALID, "备注不能超过 200 个字符");
        }
        if (remark != null && remark.isEmpty()) {
            remark = null;
        }
        String requestId = normalizeRequestId(dto.getRequestId());
        LocalDateTime now = LocalDateTime.now();
        LineEvaluationEntity entity = new LineEvaluationEntity();
        entity.setId(IdGenerator.nextId());
        entity.setStatYear(now.getYear());
        entity.setEvaluatorPersonId(evaluatorId);
        entity.setEvaluateePersonId(evaluateeId);
        entity.setScore(score);
        entity.setRemark(remark);
        entity.setEvaluatedAt(now);
        entity.setRequestId(requestId);
        entity.setCreatedAt(now);
        try {
            evaluationMapper.insert(entity);
        } catch (DuplicateKeyException e) {
            throw new BizException(ErrorCode.PARAM_INVALID, "请勿重复提交");
        }
        log.info("提交主观评价 id={} evaluator={} evaluatee={} score={} year={} operator={}",
                entity.getId(), evaluatorId, evaluateeId, score, entity.getStatYear(), user.getUserId());
        return toVO(entity, querySupport.personMap());
    }

    // ------------------------------------------------------------------ 内部方法

    private List<LineEvaluationEntity> evaluationsOf(LinePeriod period) {
        return evaluationMapper.selectList(Wrappers.<LineEvaluationEntity>lambdaQuery()
                .eq(LineEvaluationEntity::getStatYear, period.getYear())
                .ge(LineEvaluationEntity::getEvaluatedAt, period.getStart())
                .lt(LineEvaluationEntity::getEvaluatedAt, period.getEnd()));
    }

    private String normalizeRequestId(String raw) {
        if (raw == null || raw.trim().isEmpty()) {
            return java.util.UUID.randomUUID().toString().replace("-", "");
        }
        String value = raw.trim();
        if (value.length() > 64) {
            throw new BizException(ErrorCode.PARAM_INVALID, "请求号过长");
        }
        return value;
    }

    private EvaluationVO toVO(LineEvaluationEntity e, Map<String, PersonBriefVO> names) {
        EvaluationVO vo = new EvaluationVO();
        vo.setId(e.getId());
        vo.setStatYear(e.getStatYear());
        vo.setEvaluatorPersonId(e.getEvaluatorPersonId());
        String evaluatorName = querySupport.nameOf(names, e.getEvaluatorPersonId());
        vo.setEvaluatorName(evaluatorName.isEmpty() ? "系统管理员" : evaluatorName);
        vo.setEvaluateePersonId(e.getEvaluateePersonId());
        vo.setEvaluateeName(querySupport.nameOf(names, e.getEvaluateePersonId()));
        vo.setScore(e.getScore() == null ? null : e.getScore().setScale(2, RoundingMode.HALF_UP));
        vo.setRemark(e.getRemark());
        vo.setEvaluatedAt(e.getEvaluatedAt() == null ? null : TIME_FMT.format(e.getEvaluatedAt()));
        return vo;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void saveRanks(EvaluationRankSaveDTO dto) {
        AuthUser user = accessSupport.requireLogin();
        if (!accessSupport.isManager(user) && !accessSupport.isTeamLeader(user)) {
            throw new BizException(ErrorCode.NO_PERMISSION, "仅团队负责人或系统管理员可保存主观评价排名");
        }
        EvaluationRankSaveDTO q = dto == null ? new EvaluationRankSaveDTO() : dto;
        int year = settingService.parseYear(q.getYear());
        LinePeriod period = LinePeriod.resolve(year, q.getPeriodType(), q.getPeriodNo());
        if (!period.isCurrent()) {
            throw new BizException(ErrorCode.PARAM_INVALID, "仅可保存当前周期的成员排名");
        }
        List<PersonBriefVO> participants = accessSupport.participants();
        int maxRank = participants.size();
        Set<String> participantIds = new HashSet<>();
        for (PersonBriefVO p : participants) {
            participantIds.add(p.getPersonId());
        }
        List<EvaluationRankSaveDTO.Item> items = q.getItems() == null ? new ArrayList<>() : q.getItems();
        if (items.size() != maxRank) {
            throw new BizException(ErrorCode.PARAM_INVALID, "请为全部参评成员设置名次");
        }
        Set<String> seen = new HashSet<>();
        List<LineEvalRankEntity> rows = new ArrayList<>(items.size());
        LocalDateTime now = LocalDateTime.now();
        String operator = user.getUserId();
        for (EvaluationRankSaveDTO.Item item : items) {
            if (item == null || item.getPersonId() == null || item.getPersonId().trim().isEmpty()) {
                throw new BizException(ErrorCode.PARAM_INVALID, "参评成员不能为空");
            }
            String personId = item.getPersonId().trim();
            if (!participantIds.contains(personId)) {
                throw new BizException(ErrorCode.PARAM_INVALID, "该成员不在当前参评范围");
            }
            if (!seen.add(personId)) {
                throw new BizException(ErrorCode.PARAM_INVALID, "参评成员重复");
            }
            Integer rankNo = item.getRankNo();
            if (rankNo == null || rankNo < 1 || rankNo > maxRank) {
                throw new BizException(ErrorCode.PARAM_INVALID, "名次须为 1~" + maxRank + " 的整数");
            }
            LineEvalRankEntity row = new LineEvalRankEntity();
            row.setId(IdGenerator.nextId());
            row.setStatYear(year);
            row.setPeriodType(period.getType().getCode());
            row.setPeriodNo(period.getPeriodNo() == null ? 0 : period.getPeriodNo());
            row.setPersonId(personId);
            row.setRankNo(rankNo);
            row.setCreatedAt(now);
            row.setUpdatedAt(now);
            row.setUpdatedBy(operator);
            rows.add(row);
        }
        rankMapper.delete(Wrappers.<LineEvalRankEntity>lambdaQuery()
                .eq(LineEvalRankEntity::getStatYear, year)
                .eq(LineEvalRankEntity::getPeriodType, period.getType().getCode())
                .eq(LineEvalRankEntity::getPeriodNo, period.getPeriodNo() == null ? 0 : period.getPeriodNo()));
        for (LineEvalRankEntity row : rows) {
            rankMapper.insert(row);
        }
        log.info("保存主观评价成员排名 year={} period={} members={} operator={}",
                year, period.getLabel(), rows.size(), operator);
    }

    /** 读取某周期已保存的成员排名：personId -> rankNo。 */
    private Map<String, Integer> rankMapOf(LinePeriod period) {
        int periodNo = period.getPeriodNo() == null ? 0 : period.getPeriodNo();
        List<LineEvalRankEntity> rows = rankMapper.selectList(Wrappers.<LineEvalRankEntity>lambdaQuery()
                .eq(LineEvalRankEntity::getStatYear, period.getYear())
                .eq(LineEvalRankEntity::getPeriodType, period.getType().getCode())
                .eq(LineEvalRankEntity::getPeriodNo, periodNo));
        Map<String, Integer> map = new HashMap<>();
        if (rows != null) {
            for (LineEvalRankEntity row : rows) {
                if (row.getPersonId() != null && row.getRankNo() != null) {
                    map.put(row.getPersonId(), row.getRankNo());
                }
            }
        }
        return map;
    }
}
