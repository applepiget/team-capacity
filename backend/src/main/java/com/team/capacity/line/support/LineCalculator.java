package com.team.capacity.line.support;

import com.team.capacity.line.entity.LineEntity;
import com.team.capacity.line.entity.LineEvaluationEntity;
import com.team.capacity.line.entity.LineScoreRecordEntity;
import com.team.capacity.line.entity.LineSettingEntity;
import com.team.capacity.line.enums.LineRankingModeEnum;
import com.team.capacity.line.enums.LineRecordStatusEnum;
import com.team.capacity.line.enums.TieBreakerEnum;
import com.team.capacity.line.enums.TieModeEnum;
import com.team.capacity.line.vo.BreakdownItemVO;
import com.team.capacity.line.vo.ComprehensiveRowVO;
import com.team.capacity.line.vo.DimensionRankRowVO;
import com.team.capacity.line.vo.WaitingRowVO;
import com.team.capacity.person.vo.PersonBriefVO;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Function;

/**
 * 条线积分、客观得分、贡献度、排名与名次计算的唯一实现（单点）。
 *
 * <p>纯计算：不访问数据库；所有分数使用 BigDecimal 定点，最多 2 位小数；排名与名次
 * 由 {@link #computeRanks} 统一处理，维度排名与综合排名共用同一套同分规则。</p>
 */
@Component
public class LineCalculator {

    /** 时间展示格式 */
    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern(LineConstants.TIME_PATTERN);

    /** 上限 100.00 */
    private static final BigDecimal HUNDRED = new BigDecimal("100.00");

    /** 权重分母 100 */
    private static final BigDecimal WEIGHT_BASE = new BigDecimal("100");

    /**
     * 综合排名计算结果。
     */
    public static class ComprehensiveResult {

        private final List<ComprehensiveRowVO> rows;

        private final List<WaitingRowVO> waiting;

        public ComprehensiveResult(List<ComprehensiveRowVO> rows, List<WaitingRowVO> waiting) {
            this.rows = rows;
            this.waiting = waiting;
        }

        public List<ComprehensiveRowVO> getRows() {
            return rows;
        }

        public List<WaitingRowVO> getWaiting() {
            return waiting;
        }
    }

    /**
     * 维度是否参与某年度统计：创建年度不晚于该年度；未删除，或删除年度晚于该年度（已结束历史年度保留）。
     *
     * @param line 维度
     * @param year 统计年度
     * @return true 表示参与该年度统计
     */
    public static boolean includesInYear(LineEntity line, int year) {
        int createdYear = line.getCreatedAt() == null ? LineConstants.MIN_YEAR : line.getCreatedAt().getYear();
        if (createdYear > year) {
            return false;
        }
        if (!Integer.valueOf(1).equals(line.getIsDeleted())) {
            return true;
        }
        return line.getDeletedAt() != null && line.getDeletedAt().getYear() > year;
    }

    /**
     * 维度当前是否有效（未删除；用于当前年度写操作判断）。
     *
     * @param line 维度
     * @return true 表示有效
     */
    public static boolean isEffective(LineEntity line) {
        return line != null && !Integer.valueOf(1).equals(line.getIsDeleted());
    }

    /**
     * 统一名次分配：入参必须已按「主分数降序 → 辅助项 → 姓名/ID 稳定顺序」排好。
     * 相邻两项主分数与全部辅助项都相同则同名次；COMPETITION 占位、DENSE 不占位。
     *
     * @param sorted   已排序列表
     * @param primary  主分数提取器
     * @param breakers 辅助项比较器（compare==0 表示该项相同）
     * @param mode     并列名次方式
     * @param setter   名次写入器
     * @param <T>      元素类型
     */
    public static <T> void computeRanks(List<T> sorted, Function<T, BigDecimal> primary,
                                        List<Comparator<T>> breakers, TieModeEnum mode,
                                        BiConsumer<T, Integer> setter) {
        if (sorted == null || sorted.isEmpty()) {
            return;
        }
        TieModeEnum effectiveMode = mode == null ? TieModeEnum.COMPETITION : mode;
        int prevRank = 1;
        for (int i = 0; i < sorted.size(); i++) {
            T cur = sorted.get(i);
            int rank;
            if (i == 0) {
                rank = 1;
            } else {
                T prev = sorted.get(i - 1);
                boolean tie = sameValue(primary, prev, cur);
                if (tie && breakers != null) {
                    for (Comparator<T> breaker : breakers) {
                        if (breaker.compare(prev, cur) != 0) {
                            tie = false;
                            break;
                        }
                    }
                }
                rank = tie ? prevRank : (effectiveMode == TieModeEnum.DENSE ? prevRank + 1 : i + 1);
            }
            setter.accept(cur, rank);
            prevRank = rank;
        }
    }

    private static <T> boolean sameValue(Function<T, BigDecimal> primary, T a, T b) {
        BigDecimal va = primary.apply(a);
        BigDecimal vb = primary.apply(b);
        if (va == null || vb == null) {
            return va == vb;
        }
        return va.compareTo(vb) == 0;
    }

    // ------------------------------------------------------------------ 维度排名

    /**
     * 维度排名（带主观分用于 SUBJECTIVE_SCORE 辅助项）。
     *
     * @param line         维度
     * @param participants 参评成员
     * @param lineRecords  该维度年度有效记录
     * @param subjective   各成员当前年度当前主观分（可空）
     * @param setting      年度配置
     * @return 排行行
     */
    public List<DimensionRankRowVO> rankDimension(LineEntity line, List<PersonBriefVO> participants,
                                                  List<LineScoreRecordEntity> lineRecords,
                                                  Map<String, BigDecimal> subjective,
                                                  LineSettingEntity setting) {
        Map<String, BigDecimal> scoreMap = new HashMap<>();
        Map<String, LocalDateTime> recentMap = new HashMap<>();
        for (LineScoreRecordEntity r : lineRecords) {
            scoreMap.merge(r.getMemberPersonId(), r.getSignedScore() == null ? BigDecimal.ZERO : r.getSignedScore(), BigDecimal::add);
            if (r.getOccurredAt() != null) {
                LocalDateTime old = recentMap.get(r.getMemberPersonId());
                if (old == null || r.getOccurredAt().isAfter(old)) {
                    recentMap.put(r.getMemberPersonId(), r.getOccurredAt());
                }
            }
        }
        List<DimItem> items = new ArrayList<>();
        for (PersonBriefVO p : participants) {
            DimItem item = new DimItem();
            item.personId = p.getPersonId();
            item.personName = p.getPersonName();
            item.score = scale2(scoreMap.getOrDefault(p.getPersonId(), BigDecimal.ZERO));
            item.recent = recentMap.get(p.getPersonId());
            item.subjective = subjective == null ? null : subjective.get(p.getPersonId());
            item.lineLeader = line.getLeaderPersonId() != null && line.getLeaderPersonId().equals(p.getPersonId());
            items.add(item);
        }
        List<TieBreakerEnum> breakers = LineTexts.parseBreakers(setting.getTieBreakers());
        Comparator<DimItem> primaryCmp = Comparator.comparing((DimItem i) -> i.score, Comparator.reverseOrder());
        Comparator<DimItem> sortCmp = primaryCmp;
        List<Comparator<DimItem>> rankBreakers = new ArrayList<>();
        for (TieBreakerEnum b : breakers) {
            if (b == TieBreakerEnum.RECENT_RECORD_TIME) {
                Comparator<DimItem> c = Comparator.comparing(i -> i.recent, Comparator.nullsLast(Comparator.reverseOrder()));
                sortCmp = sortCmp.thenComparing(c);
                rankBreakers.add(c);
            } else if (b == TieBreakerEnum.SUBJECTIVE_SCORE) {
                Comparator<DimItem> c = Comparator.comparing(i -> i.subjective, Comparator.nullsLast(Comparator.reverseOrder()));
                sortCmp = sortCmp.thenComparing(c);
                rankBreakers.add(c);
            }
        }
        sortCmp = sortCmp.thenComparing(i -> i.personName == null ? "" : i.personName)
                .thenComparing(i -> i.personId == null ? "" : i.personId);
        items.sort(sortCmp);
        TieModeEnum mode = TieModeEnum.fromCode(setting.getTieMode());
        computeRanks(items, i -> i.score, rankBreakers, mode, (item, rank) -> item.rank = rank);

        List<DimensionRankRowVO> rows = new ArrayList<>(items.size());
        for (DimItem item : items) {
            DimensionRankRowVO vo = new DimensionRankRowVO();
            vo.setRank(item.rank);
            vo.setPersonId(item.personId);
            vo.setPersonName(item.personName);
            vo.setScore(item.score);
            vo.setRecentRecordTime(item.recent == null ? null : TIME_FMT.format(item.recent));
            vo.setLineLeader(item.lineLeader);
            rows.add(vo);
        }
        return rows;
    }

    /**
     * 取该年度各成员当前主观分：每名成员按评价时间最新的一条（同刻取写入较晚者）。
     *
     * @param evaluations 该年度全部评价记录
     * @return 成员 ID → 当前主观分（无评价不出现）
     */
    public Map<String, BigDecimal> currentSubjectiveScores(List<LineEvaluationEntity> evaluations) {
        Map<String, LineEvaluationEntity> latest = latestEvaluations(evaluations);
        Map<String, BigDecimal> result = new HashMap<>();
        for (Map.Entry<String, LineEvaluationEntity> entry : latest.entrySet()) {
            result.put(entry.getKey(), scale2(entry.getValue().getScore()));
        }
        return result;
    }

    /**
     * 取每名成员在该年度最新一条评价。
     *
     * @param evaluations 年度评价记录
     * @return 成员 ID → 最新评价
     */
    public Map<String, LineEvaluationEntity> latestEvaluations(List<LineEvaluationEntity> evaluations) {
        Map<String, LineEvaluationEntity> latest = new HashMap<>();
        if (evaluations == null) {
            return latest;
        }
        for (LineEvaluationEntity e : evaluations) {
            LineEvaluationEntity old = latest.get(e.getEvaluateePersonId());
            if (old == null || isNewer(e, old)) {
                latest.put(e.getEvaluateePersonId(), e);
            }
        }
        return latest;
    }

    private boolean isNewer(LineEvaluationEntity a, LineEvaluationEntity b) {
        if (a.getEvaluatedAt() != null && b.getEvaluatedAt() != null) {
            int c = a.getEvaluatedAt().compareTo(b.getEvaluatedAt());
            if (c != 0) {
                return c > 0;
            }
        } else if (a.getEvaluatedAt() != null) {
            return true;
        } else if (b.getEvaluatedAt() != null) {
            return false;
        }
        if (a.getCreatedAt() != null && b.getCreatedAt() != null) {
            int c = a.getCreatedAt().compareTo(b.getCreatedAt());
            if (c != 0) {
                return c > 0;
            }
        }
        return a.getId() != null && (b.getId() == null || a.getId().compareTo(b.getId()) > 0);
    }

    // ------------------------------------------------------------------ 综合排名

    /**
     * 综合排名计算。
     *
     * @param includedLines 该年度参与统计的维度（已按 includesInYear 过滤并排序）
     * @param participants  当前参评成员
     * @param validRecords  该年度全部有效加减分记录
     * @param evaluations   该年度全部主观评价
     * @param setting       年度配置
     * @return 综合排名行与待评价成员
     */
    public ComprehensiveResult computeComprehensive(List<LineEntity> includedLines, List<PersonBriefVO> participants,
                                                    List<LineScoreRecordEntity> validRecords,
                                                    List<LineEvaluationEntity> evaluations,
                                                    Map<String, Integer> savedSubjectiveRanks,
                                                    LineSettingEntity setting) {
        Map<String, Set<String>> selfAddLines = new HashMap<>();
        Map<String, LocalDateTime> memberRecent = new HashMap<>();
        Set<String> includedIds = new HashSet<>();
        if (includedLines != null) {
            for (LineEntity line : includedLines) {
                includedIds.add(line.getId());
            }
        }
        for (LineScoreRecordEntity r : validRecords) {
            if (!includedIds.contains(r.getLineId())) {
                continue;
            }
            if (!Integer.valueOf(LineRecordStatusEnum.VALID.getCode()).equals(r.getStatus())) {
                continue;
            }
            if (Integer.valueOf(1).equals(r.getSelfAdd())) {
                selfAddLines.computeIfAbsent(r.getMemberPersonId(), k -> new HashSet<>()).add(r.getLineId());
            }
            if (r.getOccurredAt() != null) {
                LocalDateTime old = memberRecent.get(r.getMemberPersonId());
                if (old == null || r.getOccurredAt().isAfter(old)) {
                    memberRecent.put(r.getMemberPersonId(), r.getOccurredAt());
                }
            }
        }
        Map<String, List<LineScoreRecordEntity>> recordsByLine = new HashMap<>();
        for (LineScoreRecordEntity r : validRecords) {
            if (includedIds.contains(r.getLineId())
                    && Integer.valueOf(LineRecordStatusEnum.VALID.getCode()).equals(r.getStatus())) {
                recordsByLine.computeIfAbsent(r.getLineId(), k -> new ArrayList<>()).add(r);
            }
        }
        Map<String, BigDecimal> subjectiveMap = currentSubjectiveScores(evaluations);

        // 当前周期参评人数 n：加权分数口径下第 1 名 n 分、第 2 名 n−1 分、…、第 n 名 1 分
        int participantCount = participants.size();

        // 每条有效条线内按条线积分排名（条线积分仅用于名次，不再分参与综合指数）
        Map<String, List<BreakdownItemVO>> breakdownByPerson = new HashMap<>();
        Map<String, BigDecimal> totalScoreByPerson = new HashMap<>();
        Map<String, Integer> lineRankSum = new HashMap<>();
        Map<String, Integer> linePointSum = new HashMap<>();
        List<LineEntity> lines = includedLines == null ? new ArrayList<>() : includedLines;
        for (LineEntity line : lines) {
            List<DimensionRankRowVO> rankRows = rankDimension(line, participants,
                    recordsByLine.getOrDefault(line.getId(), new ArrayList<>()), subjectiveMap, setting);
            for (DimensionRankRowVO row : rankRows) {
                String pid = row.getPersonId();
                BreakdownItemVO item = new BreakdownItemVO();
                item.setLineId(line.getId());
                item.setLineName(line.getLineName());
                item.setDeleted(Integer.valueOf(1).equals(line.getIsDeleted()));
                item.setRank(row.getRank());
                item.setPoints(rankPoints(participantCount, row.getRank()));
                item.setScore(row.getScore());
                Set<String> selfLines = selfAddLines.get(pid);
                item.setHasSelfAdd(selfLines != null && selfLines.contains(line.getId()));
                breakdownByPerson.computeIfAbsent(pid, k -> new ArrayList<>()).add(item);
                lineRankSum.merge(pid, row.getRank(), Integer::sum);
                linePointSum.merge(pid, item.getPoints(), Integer::sum);
                totalScoreByPerson.merge(pid, row.getScore() == null ? BigDecimal.ZERO : row.getScore(), BigDecimal::add);
            }
        }

        // 主观名次：优先取已保存的拖拽排名；整周期均未保存时按主观分降序兜底（兼容历史数据）
        Map<String, Integer> subjectiveRank = new HashMap<>();
        Set<String> participantIds = new HashSet<>();
        for (PersonBriefVO p : participants) {
            participantIds.add(p.getPersonId());
        }
        boolean hasSavedRanks = savedSubjectiveRanks != null && !savedSubjectiveRanks.isEmpty();
        if (hasSavedRanks) {
            for (Map.Entry<String, Integer> entry : savedSubjectiveRanks.entrySet()) {
                if (entry.getKey() != null && entry.getValue() != null && participantIds.contains(entry.getKey())) {
                    subjectiveRank.put(entry.getKey(), entry.getValue());
                }
            }
        } else {
            List<PersonBriefVO> scored = new ArrayList<>();
            for (PersonBriefVO p : participants) {
                if (subjectiveMap.get(p.getPersonId()) != null) {
                    scored.add(p);
                }
            }
            TieModeEnum mode = TieModeEnum.fromCode(setting.getTieMode());
            scored.sort(Comparator.comparing((PersonBriefVO p) -> subjectiveMap.get(p.getPersonId()), Comparator.reverseOrder())
                    .thenComparing(p -> p.getPersonName() == null ? "" : p.getPersonName())
                    .thenComparing(p -> p.getPersonId() == null ? "" : p.getPersonId()));
            computeRanks(scored, p -> subjectiveMap.get(p.getPersonId()), new ArrayList<>(), mode,
                    (p, rank) -> subjectiveRank.put(p.getPersonId(), rank));
        }

        // 成员 → 负责的维度名称
        Map<String, List<String>> leaderLineNames = new HashMap<>();
        for (LineEntity line : lines) {
            if (line.getLeaderPersonId() != null && !line.getLeaderPersonId().trim().isEmpty()) {
                leaderLineNames.computeIfAbsent(line.getLeaderPersonId(), k -> new ArrayList<>()).add(line.getLineName());
            }
        }

        int ws = setting.getSubjectiveWeight() == null ? 0 : setting.getSubjectiveWeight();
        int wo = setting.getObjectiveWeight() == null ? 0 : setting.getObjectiveWeight();
        // 极端情况：年度内没有有效条线时，主观名次占全部权重
        int effWs = ws;
        int effWo = wo;
        if (lines.isEmpty() && wo > 0) {
            effWs = ws + wo;
            effWo = 0;
        }
        BigDecimal lineCount = BigDecimal.valueOf(Math.max(lines.size(), 1));
        List<TieBreakerEnum> breakers = LineTexts.parseBreakers(setting.getTieBreakers());
        TieModeEnum mode = TieModeEnum.fromCode(setting.getTieMode());

        List<CompItem> ranked = new ArrayList<>();
        List<WaitingRowVO> waiting = new ArrayList<>();
        List<PersonBriefVO> sortedParticipants = new ArrayList<>(participants);
        sortedParticipants.sort(Comparator.comparing(p -> p.getPersonName() == null ? "" : p.getPersonName()));

        for (PersonBriefVO p : sortedParticipants) {
            String pid = p.getPersonId();
            List<BreakdownItemVO> breakdown = breakdownByPerson.getOrDefault(pid, new ArrayList<>());
            BigDecimal totalScore = scale2(totalScoreByPerson.getOrDefault(pid, BigDecimal.ZERO));
            BigDecimal avgRank;
            BigDecimal avgPoints;
            if (lines.isEmpty()) {
                avgRank = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
                avgPoints = avgRank;
            } else {
                int sum = lineRankSum.getOrDefault(pid, 0);
                avgRank = BigDecimal.valueOf(sum).divide(lineCount, 2, RoundingMode.HALF_UP);
                avgPoints = BigDecimal.valueOf(linePointSum.getOrDefault(pid, 0))
                        .divide(lineCount, 2, RoundingMode.HALF_UP);
            }
            Integer sRank = subjectiveRank.get(pid);
            List<String> myLeaderLines = leaderLineNames.get(pid);
            String leaderNames = myLeaderLines == null ? "" : String.join("、", myLeaderLines);

            if (ws > 0 && sRank == null) {
                WaitingRowVO w = new WaitingRowVO();
                w.setPersonId(pid);
                w.setPersonName(p.getPersonName());
                w.setTotalScore(totalScore);
                w.setLineAvgRank(avgRank);
                w.setLineAvgPoints(avgPoints);
                w.setLineLeader(!leaderNames.isEmpty());
                w.setLeaderLineNames(leaderNames);
                waiting.add(w);
                continue;
            }
            BigDecimal sPart = sRank == null ? BigDecimal.ZERO : BigDecimal.valueOf(sRank);
            BigDecimal composite = sPart.multiply(BigDecimal.valueOf(effWs))
                    .add(avgRank.multiply(BigDecimal.valueOf(effWo)))
                    .divide(WEIGHT_BASE, 2, RoundingMode.HALF_UP);
            BigDecimal sPoints = sRank == null ? null : BigDecimal.valueOf(rankPoints(participantCount, sRank));
            BigDecimal sPointsPart = sPoints == null ? BigDecimal.ZERO : sPoints;
            BigDecimal compositePoints = sPointsPart.multiply(BigDecimal.valueOf(effWs))
                    .add(avgPoints.multiply(BigDecimal.valueOf(effWo)))
                    .divide(WEIGHT_BASE, 2, RoundingMode.HALF_UP);
            CompItem item = new CompItem();
            item.personId = pid;
            item.personName = p.getPersonName();
            item.subjectiveRank = sRank;
            item.subjectivePoints = sPoints;
            item.lineAvgRank = avgRank;
            item.lineAvgPoints = avgPoints;
            item.composite = composite;
            item.compositePoints = compositePoints;
            item.recent = memberRecent.get(pid);
            item.breakdown = breakdown;
            item.leaderNames = leaderNames;
            ranked.add(item);
        }

        // 加权名次：综合指数越小越靠前；加权分数：综合得分越大越靠前；同分按配置辅助项（最近加减分时间较近 / 主观名次更靠前）
        boolean pointMode = LineRankingModeEnum.fromCode(setting.getRankingMode()) == LineRankingModeEnum.POINT;
        Comparator<CompItem> sortCmp = pointMode
                ? Comparator.comparing(i -> i.compositePoints, Comparator.reverseOrder())
                : Comparator.comparing(i -> i.composite);
        List<Comparator<CompItem>> rankBreakers = new ArrayList<>();
        for (TieBreakerEnum b : breakers) {
            if (b == TieBreakerEnum.RECENT_RECORD_TIME) {
                Comparator<CompItem> c = Comparator.comparing(i -> i.recent, Comparator.nullsLast(Comparator.reverseOrder()));
                sortCmp = sortCmp.thenComparing(c);
                rankBreakers.add(c);
            } else if (b == TieBreakerEnum.SUBJECTIVE_SCORE) {
                Comparator<CompItem> c = Comparator.comparing(i -> i.subjectiveRank, Comparator.nullsLast(Comparator.naturalOrder()));
                sortCmp = sortCmp.thenComparing(c);
                rankBreakers.add(c);
            }
        }
        sortCmp = sortCmp.thenComparing(i -> i.personName == null ? "" : i.personName)
                .thenComparing(i -> i.personId == null ? "" : i.personId);
        ranked.sort(sortCmp);
        if (pointMode) {
            computeRanks(ranked, i -> i.compositePoints, rankBreakers, mode, (item, rank) -> item.rank = rank);
        } else {
            computeRanks(ranked, i -> i.composite, rankBreakers, mode, (item, rank) -> item.rank = rank);
        }

        List<ComprehensiveRowVO> rows = new ArrayList<>(ranked.size());
        for (CompItem item : ranked) {
            ComprehensiveRowVO vo = new ComprehensiveRowVO();
            vo.setRank(item.rank);
            vo.setPersonId(item.personId);
            vo.setPersonName(item.personName);
            vo.setSubjectiveRank(item.subjectiveRank);
            vo.setSubjectivePoints(item.subjectivePoints);
            vo.setLineAvgRank(item.lineAvgRank);
            vo.setLineAvgPoints(item.lineAvgPoints);
            vo.setCompositeIndex(item.composite);
            vo.setCompositePoints(item.compositePoints);
            vo.setBreakdown(item.breakdown);
            vo.setLineLeader(!item.leaderNames.isEmpty());
            vo.setLeaderLineNames(item.leaderNames);
            rows.add(vo);
        }
        waiting.sort(Comparator.comparing(w -> w.getPersonName() == null ? "" : w.getPersonName()));
        return new ComprehensiveResult(rows, waiting);
    }

    /**
     * 贡献度计算：C = (S × ws + O × wo) ÷ 100，HALF_UP 保留 2 位。
     *
     * @param subjective 当前主观分（ws=0 时可空）
     * @param objective  客观得分
     * @param ws         主观权重
     * @param wo         客观权重
     * @return 贡献度（2 位小数）
     */
    public static BigDecimal contribution(BigDecimal subjective, BigDecimal objective, int ws, int wo) {
        BigDecimal s = ws == 0 || subjective == null ? BigDecimal.ZERO : subjective;
        BigDecimal o = wo == 0 || objective == null ? BigDecimal.ZERO : objective;
        BigDecimal weighted = s.multiply(BigDecimal.valueOf(ws)).add(o.multiply(BigDecimal.valueOf(wo)));
        return weighted.divide(WEIGHT_BASE, 2, RoundingMode.HALF_UP);
    }

    /**
     * 客观得分：min(100, max(0, base + P))。
     *
     * @param value 未封顶值
     * @return 0.00~100.00（2 位小数）
     */
    public static BigDecimal clamp(BigDecimal value) {
        BigDecimal v = value == null ? BigDecimal.ZERO : value;
        if (v.compareTo(BigDecimal.ZERO) < 0) {
            v = BigDecimal.ZERO;
        }
        if (v.compareTo(HUNDRED) > 0) {
            v = HUNDRED;
        }
        return v.setScale(2, RoundingMode.HALF_UP);
    }

    /**
     * 名次折算分：第 1 名 n 分、第 2 名 n−1 分、…、第 n 名 1 分（n 为参评人数）。
     *
     * @param participantCount 参评人数
     * @param rank             名次（1 起）
     * @return 折算分
     */
    static int rankPoints(int participantCount, int rank) {
        return Math.max(participantCount - rank + 1, 0);
    }

    private static BigDecimal scale2(BigDecimal value) {
        return (value == null ? BigDecimal.ZERO : value).setScale(2, RoundingMode.HALF_UP);
    }

    /** 维度排名内部排序项 */
    private static class DimItem {
        private String personId;
        private String personName;
        private BigDecimal score;
        private BigDecimal subjective;
        private LocalDateTime recent;
        private boolean lineLeader;
        private int rank;
    }

    /** 综合排名内部排序项 */
    private static class CompItem {
        private String personId;
        private String personName;
        private Integer subjectiveRank;
        private BigDecimal subjectivePoints;
        private BigDecimal lineAvgRank;
        private BigDecimal lineAvgPoints;
        private BigDecimal composite;
        private BigDecimal compositePoints;
        private LocalDateTime recent;
        private List<BreakdownItemVO> breakdown;
        private String leaderNames;
        private int rank;
    }
}
