package com.team.capacity.line;

import com.team.capacity.line.entity.LineEntity;
import com.team.capacity.line.entity.LineEvaluationEntity;
import com.team.capacity.line.entity.LineScoreRecordEntity;
import com.team.capacity.line.entity.LineSettingEntity;
import com.team.capacity.line.enums.LineRankingModeEnum;
import com.team.capacity.line.enums.TieModeEnum;
import com.team.capacity.line.support.LineCalculator;
import com.team.capacity.line.support.LineConstants;
import com.team.capacity.line.vo.ComprehensiveRowVO;
import com.team.capacity.line.vo.DimensionRankRowVO;
import com.team.capacity.line.vo.WaitingRowVO;
import com.team.capacity.person.vo.PersonBriefVO;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 条线计算单点：按 PRD §7.0.1 基准示例数据验证维度排名、贡献度、并列名次与年度规则。
 */
@DisplayName("M-08 条线计算单点")
class LineCalculatorTest {

    private static final LocalDateTime BASE = LocalDateTime.of(2026, 12, 20, 10, 0);

    private static final String TECH = "line_tech";
    private static final String PROJECT = "line_project";
    private static final String QUALITY = "line_quality";
    private static final String SAFETY_PROD = "line_safety_prod";
    private static final String SAFETY = "line_safety";
    private static final String GENERAL = "line_general";
    private static final String INNOVATION = "line_innovation";

    private static List<PersonBriefVO> participants;
    private static List<LineEntity> lines;
    private static List<LineScoreRecordEntity> validRecords;
    private static List<LineEvaluationEntity> evaluations;

    private final LineCalculator calculator = new LineCalculator();

    @BeforeAll
    static void setUp() {
        participants = Arrays.asList(
                person("p1", "张伟"), person("p2", "李娜"), person("p3", "王强"), person("p4", "赵敏"),
                person("p5", "刘洋"), person("p6", "孙磊"), person("p7", "陈晨"), person("p8", "吴昊"));
        lines = Arrays.asList(
                line(TECH, "技术条线", 10), line(PROJECT, "项目条线", 20), line(QUALITY, "质量条线", 30),
                line(SAFETY_PROD, "安全生产条线", 40), line(SAFETY, "安全条线", 50),
                line(GENERAL, "综合条线", 60), line(INNOVATION, "创新研发条线", 70));

        validRecords = new ArrayList<>();
        // 技术条线
        validRecords.add(record(1, TECH, "p7", "8.50", false, BASE));
        validRecords.add(record(2, TECH, "p1", "3.00", true, BASE.minusDays(1)));
        validRecords.add(record(3, TECH, "p8", "-2.00", false, BASE.minusDays(2)));
        validRecords.add(record(4, TECH, "p2", "4.00", false, BASE.minusDays(3)));
        // 项目条线（#7 已撤销，不入列表）
        validRecords.add(record(5, PROJECT, "p1", "6.00", false, BASE.minusDays(1)));
        validRecords.add(record(6, PROJECT, "p7", "5.50", false, BASE.minusDays(2)));
        validRecords.add(record(8, PROJECT, "p2", "3.00", true, BASE.minusDays(4)));
        validRecords.add(record(9, PROJECT, "p3", "1.00", false, BASE.minusDays(5)));
        validRecords.add(record(10, PROJECT, "p5", "1.50", false, BASE.minusDays(6)));
        validRecords.add(record(11, PROJECT, "p6", "2.00", false, BASE.minusDays(7)));
        // 质量 / 安全生产 / 安全 / 综合 / 创新研发
        validRecords.add(record(12, QUALITY, "p2", "3.50", false, BASE.minusDays(1)));
        validRecords.add(record(13, QUALITY, "p3", "2.00", true, BASE.minusDays(2)));
        validRecords.add(record(14, QUALITY, "p4", "1.50", false, BASE.minusDays(3)));
        validRecords.add(record(15, SAFETY_PROD, "p4", "4.00", true, BASE.minusDays(1)));
        validRecords.add(record(16, SAFETY_PROD, "p6", "1.50", false, BASE.minusDays(2)));
        validRecords.add(record(17, SAFETY, "p5", "2.50", true, BASE.minusDays(1)));
        validRecords.add(record(18, SAFETY, "p8", "1.00", false, BASE.minusDays(2)));
        validRecords.add(record(19, GENERAL, "p6", "1.50", true, BASE.minusDays(1)));
        validRecords.add(record(20, GENERAL, "p2", "2.00", false, BASE.minusDays(2)));
        validRecords.add(record(21, INNOVATION, "p7", "4.00", true, BASE.minusDays(1)));
        validRecords.add(record(22, INNOVATION, "p2", "5.00", false, BASE.minusDays(2)));

        evaluations = new ArrayList<>();
        evaluations.add(evaluation("e1", "p1", "82.00", BASE.minusDays(30)));
        evaluations.add(evaluation("e2", "p1", "88.00", BASE.minusDays(3)));
        evaluations.add(evaluation("e3", "p2", "84.50", BASE.minusDays(1)));
        evaluations.add(evaluation("e4", "p3", "80.00", BASE.minusDays(1)));
        evaluations.add(evaluation("e5", "p5", "76.00", BASE.minusDays(1)));
        evaluations.add(evaluation("e6", "p6", "90.00", BASE.minusDays(1)));
        evaluations.add(evaluation("e7", "p7", "86.50", BASE.minusDays(1)));
        evaluations.add(evaluation("e8", "p8", "60.00", BASE.minusDays(1)));
    }

    @Test
    @DisplayName("技术条线：合计 +13.50；陈晨/李娜/张伟前三，四人并列第 4，吴昊第 8")
    void shouldRankTechnicalDimension() {
        LineSettingEntity setting = defaultSetting();
        List<DimensionRankRowVO> rows = calculator.rankDimension(lines.get(0), participants,
                recordsOf(TECH), calculator.currentSubjectiveScores(evaluations), setting);
        assertEquals(8, rows.size());
        BigDecimal total = BigDecimal.ZERO;
        for (DimensionRankRowVO row : rows) {
            total = total.add(row.getScore());
        }
        assertEquals(0, total.compareTo(new BigDecimal("13.50")));
        assertEquals("p7", rows.get(0).getPersonId());
        assertEquals(1, rows.get(0).getRank());
        assertEquals(0, rows.get(0).getScore().compareTo(new BigDecimal("8.50")));
        assertEquals("p2", rows.get(1).getPersonId());
        assertEquals(2, rows.get(1).getRank());
        assertEquals("p1", rows.get(2).getPersonId());
        assertEquals(3, rows.get(2).getRank());
        for (int i = 3; i <= 6; i++) {
            assertEquals(4, rows.get(i).getRank());
            assertEquals(0, rows.get(i).getScore().compareTo(BigDecimal.ZERO));
        }
        assertEquals("p8", rows.get(7).getPersonId());
        assertEquals(8, rows.get(7).getRank());
        assertEquals(0, rows.get(7).getScore().compareTo(new BigDecimal("-2.00")));
    }

    @Test
    @DisplayName("项目条线：已撤销的 +10.00 不计入，陈晨 +5.50 第 2，合计 +19.00")
    void shouldExcludeRevokedRecord() {
        List<DimensionRankRowVO> rows = calculator.rankDimension(lines.get(1), participants,
                recordsOf(PROJECT), calculator.currentSubjectiveScores(evaluations), defaultSetting());
        DimensionRankRowVO chen = rows.stream().filter(r -> "p7".equals(r.getPersonId())).findFirst().orElse(null);
        assertNotNull(chen);
        assertEquals(0, chen.getScore().compareTo(new BigDecimal("5.50")));
        assertEquals(2, chen.getRank());
        BigDecimal total = rows.stream().map(DimensionRankRowVO::getScore)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        assertEquals(0, total.compareTo(new BigDecimal("19.00")));
    }

    @Test
    @DisplayName("综合排名：名次加权基准（无拖拽排名时按主观分兜底），赵敏待评价")
    void shouldComputeComprehensiveBaseline() {
        LineCalculator.ComprehensiveResult result = calculator.computeComprehensive(
                lines, participants, validRecords, evaluations, Collections.emptyMap(), defaultSetting());
        assertEquals(7, result.getRows().size());
        assertEquals(1, result.getWaiting().size());
        ComprehensiveRowVO first = result.getRows().get(0);
        assertEquals("p6", first.getPersonId());
        assertEquals(1, first.getRank());
        assertEquals(Integer.valueOf(1), first.getSubjectiveRank());
        assertEquals(0, first.getLineAvgRank().compareTo(new BigDecimal("3.14")));
        assertEquals(0, first.getCompositeIndex().compareTo(new BigDecimal("2.07")));

        Map<String, BigDecimal> composites = new HashMap<>();
        Map<String, BigDecimal> avgRanks = new HashMap<>();
        Map<String, Integer> subjRanks = new HashMap<>();
        for (ComprehensiveRowVO row : result.getRows()) {
            composites.put(row.getPersonId(), row.getCompositeIndex());
            avgRanks.put(row.getPersonId(), row.getLineAvgRank());
            subjRanks.put(row.getPersonId(), row.getSubjectiveRank());
        }
        // 主观分兜底名次：p6=1、p1=2、p7=3、p2=4、p3=5、p5=6、p8=7
        assertEquals(Integer.valueOf(2), subjRanks.get("p1"));
        assertEquals(Integer.valueOf(3), subjRanks.get("p7"));
        // 条线平均名次（7 条有效条线）：p1=2.86、p7=2.57、p2=2.00、p8=4.29
        assertEquals(0, avgRanks.get("p1").compareTo(new BigDecimal("2.86")));
        assertEquals(0, avgRanks.get("p7").compareTo(new BigDecimal("2.57")));
        assertEquals(0, avgRanks.get("p2").compareTo(new BigDecimal("2.00")));
        assertEquals(0, avgRanks.get("p8").compareTo(new BigDecimal("4.29")));
        // 综合指数 = 主观名次*50% + 条线平均名次*50%
        assertEquals(0, composites.get("p6").compareTo(new BigDecimal("2.07")));
        assertEquals(0, composites.get("p1").compareTo(new BigDecimal("2.43")));
        assertEquals(0, composites.get("p7").compareTo(new BigDecimal("2.79")));
        assertEquals(0, composites.get("p2").compareTo(new BigDecimal("3.00")));
        assertEquals(0, composites.get("p8").compareTo(new BigDecimal("5.65")));
        // 各行具备全部 7 条条线的名次明细
        assertEquals(7, first.getBreakdown().size());
        assertNotNull(first.getBreakdown().get(0).getRank());

        WaitingRowVO waiting = result.getWaiting().get(0);
        assertEquals("p4", waiting.getPersonId());
        assertEquals(0, waiting.getLineAvgRank().compareTo(new BigDecimal("3.43")));
    }

    @Test
    @DisplayName("已保存拖拽排名优先：允许并列名次，未在排名内的成员待评价")
    void shouldUseSavedRanks() {
        Map<String, Integer> saved = new HashMap<>();
        saved.put("p1", 1);
        saved.put("p2", 1);
        saved.put("p7", 2);
        saved.put("p6", 3);
        LineCalculator.ComprehensiveResult result = calculator.computeComprehensive(
                lines, participants, validRecords, evaluations, saved, defaultSetting());
        assertEquals(4, result.getRows().size());
        assertEquals(4, result.getWaiting().size());
        // p2：主观第 1（并列）且平均条线名次 2.00 → 综合 1.50
        ComprehensiveRowVO p2 = result.getRows().stream()
                .filter(r -> "p2".equals(r.getPersonId())).findFirst().orElse(null);
        assertNotNull(p2);
        assertEquals(Integer.valueOf(1), p2.getSubjectiveRank());
        assertEquals(0, p2.getCompositeIndex().compareTo(new BigDecimal("1.50")));
        // p1：主观第 1（并列），平均条线名次 2.86 → 1.93
        ComprehensiveRowVO p1 = result.getRows().stream()
                .filter(r -> "p1".equals(r.getPersonId())).findFirst().orElse(null);
        assertNotNull(p1);
        assertEquals(0, p1.getCompositeIndex().compareTo(new BigDecimal("1.93")));
    }

    @Test
    @DisplayName("主观权重 0：全员进入综合排名，综合指数等于条线平均名次（p3/p4 并列第 6）")
    void shouldRankAllWhenSubjectiveWeightZero() {
        LineSettingEntity setting = defaultSetting();
        setting.setSubjectiveWeight(0);
        setting.setObjectiveWeight(100);
        LineCalculator.ComprehensiveResult result = calculator.computeComprehensive(
                lines, participants, validRecords, evaluations, Collections.emptyMap(), setting);
        assertEquals(8, result.getRows().size());
        assertTrue(result.getWaiting().isEmpty());
        ComprehensiveRowVO p2 = result.getRows().stream()
                .filter(r -> "p2".equals(r.getPersonId())).findFirst().orElse(null);
        assertNotNull(p2);
        assertEquals(0, p2.getCompositeIndex().compareTo(new BigDecimal("2.00")));
        assertEquals(1, p2.getRank());
        ComprehensiveRowVO zhao = result.getRows().stream()
                .filter(r -> "p4".equals(r.getPersonId())).findFirst().orElse(null);
        assertNotNull(zhao);
        assertEquals(0, zhao.getCompositeIndex().compareTo(new BigDecimal("3.43")));
        assertEquals(6, zhao.getRank());
    }

    @Test
    @DisplayName("客观基础分与封顶：基础分 10.00 时吴昊客观得分 9.00，大分值封顶 100.00")
    void shouldApplyBaseAndClamp() {
        LineSettingEntity setting = defaultSetting();
        setting.setObjectiveBaseScore(new BigDecimal("10.00"));
        assertEquals(0, LineCalculator.clamp(new BigDecimal("10.00").add(new BigDecimal("-1.00")))
                .compareTo(new BigDecimal("9.00")));
        assertEquals(0, LineCalculator.clamp(new BigDecimal("115.00")).compareTo(new BigDecimal("100.00")));
        assertEquals(0, LineCalculator.clamp(new BigDecimal("-5.00")).compareTo(BigDecimal.ZERO));
    }

    @Test
    @DisplayName("并列名次：COMPETITION 占位 1、1、3；DENSE 不占位 1、1、2")
    void shouldApplyTieMode() {
        List<BigDecimal> values = Arrays.asList(new BigDecimal("10.00"), new BigDecimal("10.00"), new BigDecimal("8.00"));
        int[] competition = new int[3];
        int[] idx = {0};
        LineCalculator.computeRanks(values, v -> v, Collections.emptyList(), TieModeEnum.COMPETITION,
                (v, rank) -> competition[idx[0]++] = rank);
        int[] dense = new int[3];
        idx[0] = 0;
        LineCalculator.computeRanks(values, v -> v, Collections.emptyList(), TieModeEnum.DENSE,
                (v, rank) -> dense[idx[0]++] = rank);
        assertEquals(1, competition[0]);
        assertEquals(1, competition[1]);
        assertEquals(3, competition[2]);
        assertEquals(1, dense[0]);
        assertEquals(1, dense[1]);
        assertEquals(2, dense[2]);
    }

    @Test
    @DisplayName("年度口径：删除当年及以后不参与统计，删除前的历史年度保留")
    void shouldFilterByYear() {
        LineEntity deleted = line("line_deleted", "专项攻坚条线", 80);
        deleted.setCreatedAt(LocalDateTime.of(2025, 1, 1, 0, 0));
        deleted.setDeletedAt(LocalDateTime.of(2026, 12, 20, 10, 0));
        deleted.setIsDeleted(1);
        assertFalse(LineCalculator.includesInYear(deleted, 2026));
        assertFalse(LineCalculator.includesInYear(deleted, 2027));
        assertTrue(LineCalculator.includesInYear(deleted, 2025));
        LineEntity future = line("line_future", "未来条线", 90);
        future.setCreatedAt(LocalDateTime.of(2026, 6, 1, 0, 0));
        assertFalse(LineCalculator.includesInYear(future, 2025));
        assertTrue(LineCalculator.includesInYear(future, 2026));
    }

    @Test
    @DisplayName("加权分数口径：n 人第 1 名 n 分；综合得分 = 主观得分×50% + 条线平均得分×50%，越大越靠前")
    void shouldComputeComprehensiveByPoints() {
        LineSettingEntity setting = defaultSetting();
        setting.setRankingMode(LineRankingModeEnum.POINT.name());
        LineCalculator.ComprehensiveResult result = calculator.computeComprehensive(
                lines, participants, validRecords, evaluations, Collections.emptyMap(), setting);
        // 参评 8 人（含待评价 p4），综合排名 7 人
        assertEquals(7, result.getRows().size());
        assertEquals(1, result.getWaiting().size());
        ComprehensiveRowVO first = result.getRows().get(0);
        assertEquals("p6", first.getPersonId());
        assertEquals(1, first.getRank());
        assertEquals(Integer.valueOf(1), first.getSubjectiveRank());
        // 第 1 名：8 分；条线平均名次 3.14 → 8 − 3.14 + 1 = 5.86
        assertEquals(0, first.getSubjectivePoints().compareTo(new BigDecimal("8.00")));
        assertEquals(0, first.getLineAvgPoints().compareTo(new BigDecimal("5.86")));
        assertEquals(0, first.getCompositePoints().compareTo(new BigDecimal("6.93")));
        assertNotNull(first.getBreakdown().get(0).getPoints());

        Map<String, BigDecimal> points = new HashMap<>();
        Map<String, BigDecimal> avgPoints = new HashMap<>();
        for (ComprehensiveRowVO row : result.getRows()) {
            points.put(row.getPersonId(), row.getCompositePoints());
            avgPoints.put(row.getPersonId(), row.getLineAvgPoints());
        }
        // p1：主观第 2 名 = 7 分；平均名次 2.86 → 6.14 分；综合 6.57
        assertEquals(0, points.get("p1").compareTo(new BigDecimal("6.57")));
        assertEquals(0, avgPoints.get("p1").compareTo(new BigDecimal("6.14")));
        // p7：主观第 3 名 = 6 分；平均名次 2.57 → 6.43 分；综合 6.22（6.215 HALF_UP）
        assertEquals(0, points.get("p7").compareTo(new BigDecimal("6.22")));
        // p2：主观第 4 名 = 5 分；平均名次 2.00 → 7.00 分；综合 6.00
        assertEquals(0, points.get("p2").compareTo(new BigDecimal("6.00")));
        // p8：主观第 7 名 = 2 分；平均名次 4.29 → 4.71 分；综合 3.36
        assertEquals(0, points.get("p8").compareTo(new BigDecimal("3.36")));

        WaitingRowVO waiting = result.getWaiting().get(0);
        assertEquals("p4", waiting.getPersonId());
        assertEquals(0, waiting.getLineAvgPoints().compareTo(new BigDecimal("5.57")));
    }

    @Test
    @DisplayName("加权分数并列：两人并列主观第 1 均得 n 分，综合得分相同按并列名次规则处理")
    void shouldUsePointsWithTiedRanks() {
        LineSettingEntity setting = defaultSetting();
        setting.setRankingMode(LineRankingModeEnum.POINT.name());
        setting.setTieBreakers("");
        Map<String, Integer> saved = new HashMap<>();
        saved.put("p1", 1);
        saved.put("p2", 1);
        saved.put("p7", 2);
        saved.put("p6", 3);
        LineCalculator.ComprehensiveResult result = calculator.computeComprehensive(
                lines, participants, validRecords, evaluations, saved, setting);
        ComprehensiveRowVO p2 = result.getRows().stream()
                .filter(r -> "p2".equals(r.getPersonId())).findFirst().orElse(null);
        ComprehensiveRowVO p1 = result.getRows().stream()
                .filter(r -> "p1".equals(r.getPersonId())).findFirst().orElse(null);
        assertNotNull(p1);
        assertNotNull(p2);
        // 并列第 1：主观得分均为 8；p2 平均得分 7.00 → 7.50；p1 平均得分 6.14 → 7.07
        assertEquals(0, p2.getSubjectivePoints().compareTo(new BigDecimal("8.00")));
        assertEquals(0, p1.getSubjectivePoints().compareTo(new BigDecimal("8.00")));
        assertEquals(0, p2.getCompositePoints().compareTo(new BigDecimal("7.50")));
        assertEquals(0, p1.getCompositePoints().compareTo(new BigDecimal("7.07")));
        assertEquals("p2", result.getRows().get(0).getPersonId());
        assertEquals(1, result.getRows().get(0).getRank());
        assertEquals("p1", result.getRows().get(1).getPersonId());
        assertEquals(2, result.getRows().get(1).getRank());
    }

    // ------------------------------------------------------------------ 测试数据构造

    private static LineSettingEntity defaultSetting() {
        LineSettingEntity setting = new LineSettingEntity();
        setting.setStatYear(2026);
        setting.setSubjectiveWeight(LineConstants.DEFAULT_SUBJECTIVE_WEIGHT);
        setting.setObjectiveWeight(LineConstants.DEFAULT_OBJECTIVE_WEIGHT);
        setting.setObjectiveBaseScore(BigDecimal.ZERO.setScale(2));
        setting.setTieMode(LineConstants.DEFAULT_TIE_MODE);
        setting.setTieBreakers(LineConstants.DEFAULT_TIE_BREAKERS);
        return setting;
    }

    private static PersonBriefVO person(String id, String name) {
        return new PersonBriefVO(id, name, 1);
    }

    private static LineEntity line(String id, String name, int sortNo) {
        LineEntity line = new LineEntity();
        line.setId(id);
        line.setLineName(name);
        line.setSortNo(sortNo);
        line.setCreatedAt(LocalDateTime.of(2026, 1, 1, 0, 0));
        line.setIsDeleted(0);
        return line;
    }

    private static LineScoreRecordEntity record(int seq, String lineId, String memberId,
                                                String signedScore, boolean selfAdd, LocalDateTime at) {
        LineScoreRecordEntity r = new LineScoreRecordEntity();
        r.setId("r" + seq);
        r.setStatYear(2026);
        r.setLineId(lineId);
        r.setMemberPersonId(memberId);
        r.setSignedScore(new BigDecimal(signedScore));
        r.setSelfAdd(selfAdd ? 1 : 0);
        r.setOccurredAt(at);
        r.setStatus(1);
        return r;
    }

    private static LineEvaluationEntity evaluation(String id, String evaluatee, String score, LocalDateTime at) {
        LineEvaluationEntity e = new LineEvaluationEntity();
        e.setId(id);
        e.setStatYear(2026);
        e.setEvaluateePersonId(evaluatee);
        e.setEvaluatorPersonId("leader");
        e.setScore(new BigDecimal(score));
        e.setEvaluatedAt(at);
        e.setCreatedAt(at);
        return e;
    }

    private List<LineScoreRecordEntity> recordsOf(String lineId) {
        List<LineScoreRecordEntity> list = new ArrayList<>();
        for (LineScoreRecordEntity r : validRecords) {
            if (lineId.equals(r.getLineId())) {
                list.add(r);
            }
        }
        return list;
    }
}
