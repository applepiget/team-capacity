package com.team.capacity.line.service.impl;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.team.capacity.auth.constant.PermissionCodes;
import com.team.capacity.auth.context.AuthContext;
import com.team.capacity.auth.context.AuthUser;
import com.team.capacity.common.exception.BizException;
import com.team.capacity.common.exception.ErrorCode;
import com.team.capacity.line.dto.ComprehensiveQueryDTO;
import com.team.capacity.line.dto.LineOverviewQueryDTO;
import com.team.capacity.line.enums.LineRankingModeEnum;
import com.team.capacity.line.entity.LineEntity;
import com.team.capacity.line.entity.LineEvalRankEntity;
import com.team.capacity.line.entity.LineEvaluationEntity;
import com.team.capacity.line.entity.LineScoreRecordEntity;
import com.team.capacity.line.entity.LineSettingEntity;
import com.team.capacity.line.enums.LineRecordStatusEnum;
import com.team.capacity.line.mapper.LineEvalRankMapper;
import com.team.capacity.line.mapper.LineEvaluationMapper;
import com.team.capacity.line.mapper.LineMapper;
import com.team.capacity.line.mapper.LineScoreRecordMapper;
import com.team.capacity.line.service.LinePerfService;
import com.team.capacity.line.service.LineRankingService;
import com.team.capacity.line.service.LineSettingService;
import com.team.capacity.line.support.LineAccessSupport;
import com.team.capacity.line.support.LineCalculator;
import com.team.capacity.line.support.LinePeriod;
import com.team.capacity.line.support.LineTexts;
import com.team.capacity.line.vo.ComprehensiveRankingVO;
import com.team.capacity.line.vo.DimensionRankRowVO;
import com.team.capacity.line.vo.LineOverviewVO;
import com.team.capacity.line.vo.LineRankingVO;
import com.team.capacity.line.vo.LineSummaryVO;
import com.team.capacity.person.vo.PersonBriefVO;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 条线排名查询实现：合计/明细/名次同一次查询同一份数据计算，前端只展示不重算。
 */
@Service
public class LineRankingServiceImpl implements LineRankingService {

    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final LineMapper lineMapper;

    private final LineScoreRecordMapper scoreRecordMapper;

    private final LineEvaluationMapper evaluationMapper;

    private final LineEvalRankMapper rankMapper;

    private final LineSettingService settingService;

    private final LineAccessSupport accessSupport;

    private final LineCalculator calculator;

    private final LinePerfService perfService;

    public LineRankingServiceImpl(LineMapper lineMapper, LineScoreRecordMapper scoreRecordMapper,
                                  LineEvaluationMapper evaluationMapper, LineEvalRankMapper rankMapper,
                                  LineSettingService settingService,
                                  LineAccessSupport accessSupport, LineCalculator calculator,
                                  LinePerfService perfService) {
        this.lineMapper = lineMapper;
        this.scoreRecordMapper = scoreRecordMapper;
        this.evaluationMapper = evaluationMapper;
        this.rankMapper = rankMapper;
        this.settingService = settingService;
        this.accessSupport = accessSupport;
        this.calculator = calculator;
        this.perfService = perfService;
    }

    @Override
    public LineOverviewVO overview(LineOverviewQueryDTO dto) {
        int currentYear = LocalDate.now().getYear();
        int year = settingService.parseYear(dto == null ? null : dto.getYear());
        LinePeriod period = LinePeriod.resolve(year, dto == null ? null : dto.getPeriodType(),
                dto == null ? null : dto.getPeriodNo());
        LineSettingEntity setting = settingService.getEntity(year);
        List<PersonBriefVO> participants = accessSupport.participants();
        Map<String, PersonBriefVO> participantMap = new HashMap<>();
        for (PersonBriefVO p : participants) {
            participantMap.put(p.getPersonId(), p);
        }
        List<LineEntity> allLines = allLines();
        List<LineEntity> included = allLines.stream()
                .filter(line -> LineCalculator.includesInYear(line, year))
                .collect(Collectors.toList());
        List<LineScoreRecordEntity> validRecords = validRecordsOf(period);
        List<LineEvaluationEntity> evaluations = evaluationsOf(period);
        Map<String, BigDecimal> subjectiveMap = calculator.currentSubjectiveScores(evaluations);

        // 按维度分组有效记录（只取当前参评成员的记录，非参评历史记录不进榜单）
        Map<String, List<LineScoreRecordEntity>> recordsByLine = new HashMap<>();
        for (LineScoreRecordEntity r : validRecords) {
            if (!participantMap.containsKey(r.getMemberPersonId())) {
                continue;
            }
            recordsByLine.computeIfAbsent(r.getLineId(), k -> new ArrayList<>()).add(r);
        }

        String requestedLineId = dto == null || dto.getLineId() == null ? null : dto.getLineId().trim();
        String selectedId = requestedLineId == null || requestedLineId.isEmpty()
                ? (included.isEmpty() ? null : included.get(0).getId()) : requestedLineId;
        if (selectedId != null && included.stream().noneMatch(line -> line.getId().equals(selectedId))) {
            throw new BizException(ErrorCode.NOT_FOUND, "条线不存在或已删除");
        }

        AuthUser user = AuthContext.get();
        String myPersonId = accessSupport.personIdOf(user);
        LineOverviewVO vo = new LineOverviewVO();
        vo.setYear(year);
        vo.setPeriodType(period.getType().getCode());
        vo.setPeriodNo(period.getPeriodNo());
        vo.setPeriodLabel(period.getLabel());
        vo.setCurrentYear(currentYear);
        vo.setReadonly(!period.isCurrent());
        vo.setSetting(settingService.toVO(setting));
        vo.setParticipants(participants);

        for (LineEntity line : included) {
            List<DimensionRankRowVO> rows = calculator.rankDimension(line, participants,
                    recordsByLine.getOrDefault(line.getId(), new ArrayList<>()), subjectiveMap, setting);
            BigDecimal total = BigDecimal.ZERO;
            for (DimensionRankRowVO row : rows) {
                total = total.add(row.getScore() == null ? BigDecimal.ZERO : row.getScore());
            }
            total = total.setScale(2, RoundingMode.HALF_UP);
            String[] leaderState = accessSupport.leaderState(line, participantMap);
            boolean deleted = Integer.valueOf(1).equals(line.getIsDeleted());

            LineSummaryVO summary = new LineSummaryVO();
            summary.setLineId(line.getId());
            summary.setLineName(line.getLineName());
            summary.setDeleted(deleted);
            summary.setLeaderPersonId(line.getLeaderPersonId());
            PersonBriefVO leader = line.getLeaderPersonId() == null ? null : participantMap.get(line.getLeaderPersonId());
            summary.setLeaderName(leader == null ? null : leader.getPersonName());
            summary.setLeaderState(leaderState[0]);
            summary.setLeaderStateText(leaderState[1]);
            summary.setDescription(line.getDescription());
            summary.setParticipantCount(participants.size());
            summary.setTotalScore(total);
            summary.setSortNo(line.getSortNo());
            summary.setCreatedAt(line.getCreatedAt() == null ? null : TIME_FMT.format(line.getCreatedAt()));
            vo.getLines().add(summary);

            if (line.getId().equals(selectedId)) {
                LineRankingVO ranking = new LineRankingVO();
                ranking.setLineId(line.getId());
                ranking.setLineName(line.getLineName());
                ranking.setDeleted(deleted);
                ranking.setLeaderPersonId(line.getLeaderPersonId());
                ranking.setLeaderName(summary.getLeaderName());
                ranking.setLeaderState(leaderState[0]);
                ranking.setLeaderStateText(leaderState[1]);
                ranking.setDescription(line.getDescription());
                ranking.setParticipantCount(participants.size());
                ranking.setTotalScore(total);
                ranking.setRows(rows);
                ranking.setPerf(perfService.getByYear(year, line.getId()));
                boolean full = accessSupport.isManager(user) || accessSupport.isTeamLeader(user);
                ranking.setCanScore(period.isCurrent() && !deleted
                        && user != null && user.hasPermission(PermissionCodes.LINE_SCORE)
                        && (full || (LineAccessSupport.LEADER_OK.equals(leaderState[0])
                                && myPersonId != null && myPersonId.equals(line.getLeaderPersonId()))));
                vo.setSelectedLine(ranking);
            }
        }
        return vo;
    }

    @Override
    public ComprehensiveRankingVO comprehensive(ComprehensiveQueryDTO dto) {
        accessSupport.requireComprehensiveAccess(AuthContext.get());
        int currentYear = LocalDate.now().getYear();
        int year = settingService.parseYear(dto == null ? null : dto.getYear());
        LinePeriod period = LinePeriod.resolve(year, dto == null ? null : dto.getPeriodType(),
                dto == null ? null : dto.getPeriodNo());
        LineSettingEntity setting = settingService.getEntity(year);
        List<PersonBriefVO> participants = accessSupport.participants();
        List<LineEntity> included = allLines().stream()
                .filter(line -> LineCalculator.includesInYear(line, year))
                .collect(Collectors.toList());
        Map<String, Integer> savedRanks = new HashMap<>();
        int periodNo = period.getPeriodNo() == null ? 0 : period.getPeriodNo();
        List<LineEvalRankEntity> rankRows = rankMapper.selectList(Wrappers.<LineEvalRankEntity>lambdaQuery()
                .eq(LineEvalRankEntity::getStatYear, year)
                .eq(LineEvalRankEntity::getPeriodType, period.getType().getCode())
                .eq(LineEvalRankEntity::getPeriodNo, periodNo));
        if (rankRows != null) {
            for (LineEvalRankEntity row : rankRows) {
                if (row.getPersonId() != null && row.getRankNo() != null) {
                    savedRanks.put(row.getPersonId(), row.getRankNo());
                }
            }
        }
        LineCalculator.ComprehensiveResult result = calculator.computeComprehensive(
                included, participants, validRecordsOf(period), evaluationsOf(period), savedRanks, setting);
        ComprehensiveRankingVO vo = new ComprehensiveRankingVO();
        vo.setYear(year);
        vo.setPeriodType(period.getType().getCode());
        vo.setPeriodNo(period.getPeriodNo());
        vo.setPeriodLabel(period.getLabel());
        LineRankingModeEnum rankingMode = LineRankingModeEnum.fromCode(setting.getRankingMode());
        vo.setRankingMode(rankingMode == null ? LineRankingModeEnum.RANK.name() : rankingMode.name());
        vo.setCurrentYear(currentYear);
        vo.setReadonly(!period.isCurrent());
        vo.setSetting(settingService.toVO(setting));
        vo.setFormulaText(LineTexts.formulaText(setting));
        vo.setRuleSummary(LineTexts.ruleSummaryComprehensive(setting));
        vo.setRows(result.getRows());
        vo.setWaiting(result.getWaiting());
        return vo;
    }

    // ------------------------------------------------------------------ 内部方法

    private List<LineEntity> allLines() {
        List<LineEntity> lines = lineMapper.selectList(Wrappers.<LineEntity>lambdaQuery()
                .orderByAsc(LineEntity::getSortNo)
                .orderByAsc(LineEntity::getCreatedAt)
                .orderByAsc(LineEntity::getId));
        lines.sort(Comparator.comparing(LineEntity::getSortNo, Comparator.nullsLast(Integer::compareTo))
                .thenComparing(LineEntity::getCreatedAt, Comparator.nullsLast(LocalDateTime::compareTo))
                .thenComparing(LineEntity::getId, Comparator.nullsLast(String::compareTo)));
        return lines;
    }

    private List<LineScoreRecordEntity> validRecordsOf(LinePeriod period) {
        return scoreRecordMapper.selectList(Wrappers.<LineScoreRecordEntity>lambdaQuery()
                .eq(LineScoreRecordEntity::getStatYear, period.getYear())
                .ge(LineScoreRecordEntity::getOccurredAt, period.getStart())
                .lt(LineScoreRecordEntity::getOccurredAt, period.getEnd())
                .eq(LineScoreRecordEntity::getStatus, LineRecordStatusEnum.VALID.getCode()));
    }

    private List<LineEvaluationEntity> evaluationsOf(LinePeriod period) {
        return evaluationMapper.selectList(Wrappers.<LineEvaluationEntity>lambdaQuery()
                .eq(LineEvaluationEntity::getStatYear, period.getYear())
                .ge(LineEvaluationEntity::getEvaluatedAt, period.getStart())
                .lt(LineEvaluationEntity::getEvaluatedAt, period.getEnd()));
    }
}
