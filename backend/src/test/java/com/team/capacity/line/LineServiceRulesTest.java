package com.team.capacity.line;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.team.capacity.auth.AuthTestSupport;
import com.team.capacity.auth.context.AuthContext;
import com.team.capacity.auth.context.AuthUser;
import com.team.capacity.auth.enums.DataScopeEnum;
import com.team.capacity.auth.enums.RoleEnum;
import com.team.capacity.auth.service.AccountRoleQueryService;
import com.team.capacity.auth.vo.RoleBriefVO;
import com.team.capacity.common.exception.BizException;
import com.team.capacity.common.exception.ErrorCode;
import com.team.capacity.line.dto.EvaluationCreateDTO;
import com.team.capacity.line.dto.EvaluationRankSaveDTO;
import com.team.capacity.line.dto.LineCreateDTO;
import com.team.capacity.line.dto.ScoreCreateDTO;
import com.team.capacity.line.dto.ScoreRevokeDTO;
import com.team.capacity.line.dto.SettingSaveDTO;
import com.team.capacity.line.entity.LineEntity;
import com.team.capacity.line.entity.LineEvalRankEntity;
import com.team.capacity.line.entity.LineEvaluationEntity;
import com.team.capacity.line.entity.LineProofFileEntity;
import com.team.capacity.line.entity.LineScoreRecordEntity;
import com.team.capacity.line.entity.LineSettingEntity;
import com.team.capacity.line.mapper.LineEvalRankMapper;
import com.team.capacity.line.mapper.LineEvaluationMapper;
import com.team.capacity.line.mapper.LineMapper;
import com.team.capacity.line.mapper.LineProofFileMapper;
import com.team.capacity.line.mapper.LineScoreRecordMapper;
import com.team.capacity.line.mapper.LineSettingMapper;
import com.team.capacity.line.service.LineSettingService;
import com.team.capacity.line.service.impl.LineEvaluationServiceImpl;
import com.team.capacity.line.service.impl.LineManageServiceImpl;
import com.team.capacity.line.service.impl.LineScoreServiceImpl;
import com.team.capacity.line.service.impl.LineSettingServiceImpl;
import com.team.capacity.line.dto.EvaluationOverviewQueryDTO;
import com.team.capacity.line.support.LineAccessSupport;
import com.team.capacity.line.support.LineCalculator;
import com.team.capacity.line.support.LineQuerySupport;
import com.team.capacity.line.vo.EvaluationMemberVO;
import com.team.capacity.line.vo.EvaluationOverviewVO;
import com.team.capacity.line.vo.EvaluationVO;
import com.team.capacity.line.vo.ScoreRecordVO;
import com.team.capacity.person.enums.PersonStatusEnum;
import com.team.capacity.person.enums.PersonTypeEnum;
import com.team.capacity.person.service.PersonQueryService;
import com.team.capacity.person.vo.PersonBriefVO;
import com.team.capacity.person.vo.PersonVO;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 条线服务规则单测：维度维护、主观评价、加减分（含本人加分选填证明）、撤销与规则配置校验。
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
@DisplayName("M-08 条线服务规则")
class LineServiceRulesTest {

    @Mock
    private LineMapper lineMapper;
    @Mock
    private LineScoreRecordMapper scoreMapper;
    @Mock
    private LineEvaluationMapper evaluationMapper;
    @Mock
    private LineEvalRankMapper rankMapper;
    @Mock
    private LineProofFileMapper proofFileMapper;
    @Mock
    private LineSettingMapper settingMapper;
    @Mock
    private AccountRoleQueryService accountRoleQueryService;
    @Mock
    private PersonQueryService personQueryService;
    @Mock
    private LineSettingService settingService;

    private LineAccessSupport access;
    private LineQuerySupport querySupport;
    private LineManageServiceImpl manageService;
    private LineEvaluationServiceImpl evaluationService;
    private LineScoreServiceImpl scoreService;
    private LineSettingServiceImpl settingServiceImpl;

    @BeforeAll
    static void initEntityCaches() {
        AuthTestSupport.initEntityCaches();
        register(LineEntity.class, "com.team.capacity.line.mapper.LineMapper");
        register(LineScoreRecordEntity.class, "com.team.capacity.line.mapper.LineScoreRecordMapper");
        register(LineEvaluationEntity.class, "com.team.capacity.line.mapper.LineEvaluationMapper");
        register(LineEvalRankEntity.class, "com.team.capacity.line.mapper.LineEvalRankMapper");
        register(LineProofFileEntity.class, "com.team.capacity.line.mapper.LineProofFileMapper");
        register(LineSettingEntity.class, "com.team.capacity.line.mapper.LineSettingMapper");
    }

    private static void register(Class<?> cls, String namespace) {
        MybatisConfiguration conf = new MybatisConfiguration();
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(conf, "");
        assistant.setCurrentNamespace(namespace);
        TableInfoHelper.initTableInfo(assistant, cls);
    }

    @BeforeEach
    void setUp() {
        access = new LineAccessSupport(accountRoleQueryService, personQueryService);
        querySupport = new LineQuerySupport(personQueryService);
        manageService = new LineManageServiceImpl(lineMapper, access);
        evaluationService = new LineEvaluationServiceImpl(evaluationMapper, rankMapper, settingService, access, querySupport,
                new LineCalculator());
        scoreService = new LineScoreServiceImpl(scoreMapper, lineMapper, proofFileMapper,
                settingService, access, querySupport);
        settingServiceImpl = new LineSettingServiceImpl(settingMapper, evaluationMapper, scoreMapper, access);
        when(accountRoleQueryService.listPersonIdsByRole(RoleEnum.TEAM_LEADER.getCode()))
                .thenReturn(Collections.emptyList());
        when(personQueryService.listActiveBrief()).thenReturn(Arrays.asList(
                new PersonBriefVO("p1", "张伟", 1), new PersonBriefVO("p2", "李娜", 1)));
        when(personQueryService.listActiveSelfBrief()).thenReturn(Arrays.asList(
                new PersonBriefVO("p1", "张伟", 1), new PersonBriefVO("p2", "李娜", 1)));
        when(personQueryService.listAllBrief()).thenReturn(Arrays.asList(
                new PersonBriefVO("p1", "张伟", 1), new PersonBriefVO("p2", "李娜", 1)));
    }

    @AfterEach
    void tearDown() {
        AuthContext.clear();
    }

    @Test
    @DisplayName("维度新增：同名 1004；负责人请假 1001；合法新增写入 active_name")
    void shouldValidateLineCreate() {
        AuthContext.set(manager());
        PersonVO active = person("p1", PersonStatusEnum.ON_DUTY.getCode());
        when(personQueryService.getById("p1")).thenReturn(active);
        when(accountRoleQueryService.isTeamLeader("p1")).thenReturn(false);
        LineCreateDTO dto = new LineCreateDTO();
        dto.setLineName("专项攻坚条线");
        dto.setLeaderPersonId("p1");

        when(lineMapper.selectCount(any())).thenReturn(1);
        BizException duplicate = assertThrows(BizException.class, () -> manageService.create(dto));
        assertEquals(ErrorCode.DUPLICATE.getCode(), duplicate.getCode());
        assertEquals("条线名称已存在", duplicate.getMessage());

        when(lineMapper.selectCount(any())).thenReturn(0);
        when(lineMapper.selectList(any())).thenReturn(Collections.emptyList());
        manageService.create(dto);
        ArgumentCaptor<LineEntity> captor = ArgumentCaptor.forClass(LineEntity.class);
        verify(lineMapper).insert(captor.capture());
        assertEquals("专项攻坚条线", captor.getValue().getActiveName());
        assertEquals("p1", captor.getValue().getLeaderPersonId());

        PersonVO leave = person("p3", PersonStatusEnum.LEAVE.getCode());
        when(personQueryService.getById("p3")).thenReturn(leave);
        dto.setLeaderPersonId("p3");
        BizException notEligible = assertThrows(BizException.class, () -> manageService.create(dto));
        assertEquals(ErrorCode.PARAM_INVALID.getCode(), notEligible.getCode());
        assertEquals("请假人员不能担任条线负责人", notEligible.getMessage());
    }

    @Test
    @DisplayName("参评成员仅取自岗自有人员，外援不得参评或担任条线负责人")
    void shouldExcludeOutsourceFromLineParticipantsAndLeader() {
        List<PersonBriefVO> participants = access.participants();
        assertEquals(2, participants.size());
        assertEquals("p1", participants.get(0).getPersonId());
        assertEquals("p2", participants.get(1).getPersonId());
        verify(personQueryService).listActiveSelfBrief();
        verify(personQueryService, never()).listActiveBrief();

        when(personQueryService.getById("p3"))
                .thenReturn(person("p3", PersonStatusEnum.ON_DUTY.getCode(), PersonTypeEnum.OUTSOURCE.getCode()));
        BizException outsource = assertThrows(BizException.class, () -> access.normalizeLeader("p3"));
        assertEquals(ErrorCode.PARAM_INVALID.getCode(), outsource.getCode());
        assertEquals("外援人员不能担任条线负责人", outsource.getMessage());

        when(personQueryService.getById("p1"))
                .thenReturn(person("p1", PersonStatusEnum.ON_DUTY.getCode()));
        assertEquals("p1", access.normalizeLeader("p1"));
    }

    @Test
    @DisplayName("主观评价：普通成员 1003；自评 1001；超 2 位小数 1001；合法提交成功")
    void shouldValidateEvaluation() {
        AuthContext.set(member("p1"));
        EvaluationCreateDTO dto = new EvaluationCreateDTO();
        dto.setEvaluateePersonId("p2");
        dto.setScore(new BigDecimal("88.00"));
        BizException forbidden = assertThrows(BizException.class, () -> evaluationService.create(dto));
        assertEquals(ErrorCode.NO_PERMISSION.getCode(), forbidden.getCode());

        AuthContext.set(teamLeader("p1"));
        dto.setEvaluateePersonId("p1");
        BizException self = assertThrows(BizException.class, () -> evaluationService.create(dto));
        assertEquals(ErrorCode.PARAM_INVALID.getCode(), self.getCode());
        assertEquals("不能评价本人", self.getMessage());

        dto.setEvaluateePersonId("p2");
        dto.setScore(new BigDecimal("90.555"));
        BizException scale = assertThrows(BizException.class, () -> evaluationService.create(dto));
        assertEquals("分数最多保留 2 位小数", scale.getMessage());

        dto.setScore(new BigDecimal("90.50"));
        when(personQueryService.listAllBrief()).thenReturn(Arrays.asList(
                new PersonBriefVO("p1", "张伟", 1), new PersonBriefVO("p2", "李娜", 1)));
        assertNotNull(evaluationService.create(dto));
        ArgumentCaptor<LineEvaluationEntity> captor = ArgumentCaptor.forClass(LineEvaluationEntity.class);
        verify(evaluationMapper).insert(captor.capture());
        assertEquals("p2", captor.getValue().getEvaluateePersonId());
        assertEquals(0, captor.getValue().getScore().compareTo(new BigDecimal("90.50")));
    }

    @Test
    @DisplayName("系统管理员无绑定人员可提交主观评价，评分人展示为「系统管理员」")
    void shouldAllowManagerEvaluationWithoutPersonBinding() {
        AuthContext.set(manager());
        when(personQueryService.listAllBrief()).thenReturn(Arrays.asList(
                new PersonBriefVO("p1", "张伟", 1), new PersonBriefVO("p2", "李娜", 1)));
        EvaluationCreateDTO dto = new EvaluationCreateDTO();
        dto.setEvaluateePersonId("p2");
        dto.setScore(new BigDecimal("91.00"));
        EvaluationVO vo = evaluationService.create(dto);
        assertEquals("系统管理员", vo.getEvaluatorName());
        assertNull(vo.getEvaluatorPersonId());
        assertEquals("李娜", vo.getEvaluateeName());
        ArgumentCaptor<LineEvaluationEntity> captor = ArgumentCaptor.forClass(LineEvaluationEntity.class);
        verify(evaluationMapper).insert(captor.capture());
        assertNull(captor.getValue().getEvaluatorPersonId());
    }

    @Test
    @DisplayName("评价成员总览：当前月度展示全部参评成员、周期内最新一条为当前主观分；历史月度只读且本人不可自评")
    void shouldBuildEvaluationOverviewByPeriod() {
        int year = LocalDate.now().getYear();
        int month = LocalDate.now().getMonthValue();
        when(settingService.parseYear(any())).thenReturn(year);
        LineSettingEntity setting = new LineSettingEntity();
        setting.setStatYear(year);
        when(settingService.getEntity(year)).thenReturn(setting);
        LineEvaluationEntity older = new LineEvaluationEntity();
        older.setId("e1");
        older.setStatYear(year);
        older.setEvaluateePersonId("p2");
        older.setScore(new BigDecimal("80.00"));
        older.setEvaluatedAt(LocalDateTime.now().minusMinutes(5));
        older.setCreatedAt(LocalDateTime.now().minusMinutes(5));
        LineEvaluationEntity newer = new LineEvaluationEntity();
        newer.setId("e2");
        newer.setStatYear(year);
        newer.setEvaluateePersonId("p2");
        newer.setScore(new BigDecimal("92.50"));
        newer.setRemark("本月表现优秀");
        newer.setEvaluatedAt(LocalDateTime.now().minusMinutes(1));
        newer.setCreatedAt(LocalDateTime.now().minusMinutes(1));
        when(evaluationMapper.selectList(any())).thenReturn(Arrays.asList(older, newer));

        AuthContext.set(teamLeader("p1"));
        EvaluationOverviewQueryDTO dto = new EvaluationOverviewQueryDTO();
        dto.setPeriodType("MONTH");
        dto.setPeriodNo(month);
        EvaluationOverviewVO vo = evaluationService.overview(dto);
        assertEquals(year, vo.getYear());
        assertEquals("MONTH", vo.getPeriodType());
        assertEquals(Integer.valueOf(month), vo.getPeriodNo());
        assertEquals(Boolean.FALSE, vo.getReadonly());
        assertEquals(2, vo.getParticipantCount());
        assertEquals(1, vo.getEvaluatedCount());
        assertEquals(1, vo.getPendingCount());
        assertEquals(2, vo.getMembers().size());
        EvaluationMemberVO self = vo.getMembers().stream().filter(m -> "p1".equals(m.getPersonId())).findFirst().get();
        EvaluationMemberVO other = vo.getMembers().stream().filter(m -> "p2".equals(m.getPersonId())).findFirst().get();
        assertEquals(Boolean.TRUE, self.getSelf());
        assertEquals(Boolean.FALSE, self.getCanEvaluate());
        assertNull(self.getScore());
        assertEquals(Boolean.FALSE, other.getSelf());
        assertEquals(Boolean.TRUE, other.getCanEvaluate());
        assertEquals(0, other.getScore().compareTo(new BigDecimal("92.50")));
        assertEquals(Integer.valueOf(2), other.getEvaluationCount());
        assertEquals("本月表现优秀", other.getRemark());

        AuthContext.set(manager());
        EvaluationOverviewQueryDTO history = new EvaluationOverviewQueryDTO();
        history.setPeriodType("MONTH");
        history.setPeriodNo(1);
        EvaluationOverviewVO past = evaluationService.overview(history);
        assertEquals(Boolean.TRUE, past.getReadonly());
        EvaluationMemberVO pastOther = past.getMembers().stream()
                .filter(m -> "p2".equals(m.getPersonId())).findFirst().get();
        assertEquals("系统管理员", pastOther.getEvaluatorName());
        assertEquals(Boolean.FALSE, pastOther.getCanEvaluate());

        AuthContext.set(member("p1"));
        BizException forbidden = assertThrows(BizException.class, () -> evaluationService.overview(dto));
        assertEquals(ErrorCode.NO_PERMISSION.getCode(), forbidden.getCode());
    }

    @Test
    @DisplayName("加减分：普通成员 1003；本人减分 1001；本人加分证明选填且记录 self_add=1")
    void shouldValidateScoreCreate() {
        AuthContext.set(member("p1"));
        LineEntity line = line("line_tech", "技术条线", "p2");
        when(lineMapper.selectById("line_tech")).thenReturn(line);
        ScoreCreateDTO dto = new ScoreCreateDTO();
        dto.setLineId("line_tech");
        dto.setMemberPersonId("p2");
        dto.setDirection(1);
        dto.setAmount(new BigDecimal("2.00"));
        dto.setReason("协助完成评审");
        BizException forbidden = assertThrows(BizException.class, () -> scoreService.create(dto));
        assertEquals(ErrorCode.NO_PERMISSION.getCode(), forbidden.getCode());

        line.setLeaderPersonId("p1");
        dto.setMemberPersonId("p1");
        dto.setDirection(2);
        BizException selfDeduct = assertThrows(BizException.class, () -> scoreService.create(dto));
        assertEquals("本人仅可加分，不能减分", selfDeduct.getMessage());

        dto.setDirection(1);
        dto.setProofText(null);
        dto.setProofFileIds(null);
        when(personQueryService.listAllBrief()).thenReturn(Arrays.asList(
                new PersonBriefVO("p1", "张伟", 1), new PersonBriefVO("p2", "李娜", 1)));
        assertNotNull(scoreService.create(dto));
        ArgumentCaptor<LineScoreRecordEntity> captor = ArgumentCaptor.forClass(LineScoreRecordEntity.class);
        verify(scoreMapper).insert(captor.capture());
        assertEquals(Integer.valueOf(1), captor.getValue().getSelfAdd());
        assertNull(captor.getValue().getProofText());
        assertEquals(0, captor.getValue().getSignedScore().compareTo(new BigDecimal("2.00")));
    }

    @Test
    @DisplayName("管理员/团队负责人可就任意有效条线加减分与撤销（不要求绑定人员或担任条线负责人）")
    void shouldAllowManagerAndTeamLeaderAnyLineScore() {
        LineEntity line = line("line_tech", "技术条线", "p2");
        when(lineMapper.selectById("line_tech")).thenReturn(line);
        when(personQueryService.listAllBrief()).thenReturn(Arrays.asList(
                new PersonBriefVO("p1", "张伟", 1), new PersonBriefVO("p2", "李娜", 1)));
        ScoreCreateDTO dto = new ScoreCreateDTO();
        dto.setLineId("line_tech");
        dto.setMemberPersonId("p1");
        dto.setDirection(2);
        dto.setAmount(new BigDecimal("1.50"));
        dto.setReason("材料缺失");
        AuthContext.set(manager());
        ScoreRecordVO created = scoreService.create(dto);
        assertEquals(Boolean.TRUE, created.getRevocable());
        ArgumentCaptor<LineScoreRecordEntity> captor = ArgumentCaptor.forClass(LineScoreRecordEntity.class);
        verify(scoreMapper).insert(captor.capture());
        assertEquals("test-user", captor.getValue().getOperatorPersonId());
        assertEquals(Integer.valueOf(0), captor.getValue().getSelfAdd());

        AuthContext.set(teamLeader("p3"));
        dto.setMemberPersonId("p2");
        dto.setDirection(1);
        dto.setReason("评审贡献突出");
        assertNotNull(scoreService.create(dto));

        LineScoreRecordEntity record = captor.getValue();
        record.setStatYear(LocalDate.now().getYear());
        record.setStatus(1);
        when(scoreMapper.selectById(record.getId())).thenReturn(record);
        when(scoreMapper.update(any(), any())).thenReturn(1);
        ScoreRevokeDTO revokeDto = new ScoreRevokeDTO();
        revokeDto.setRecordId(record.getId());
        revokeDto.setReason("重复录入");
        assertDoesNotThrow(() -> scoreService.revoke(revokeDto));
    }

    @Test
    @DisplayName("撤销：历史年度记录只读 1003；当前年度有效记录按条件更新为已撤销")
    void shouldRejectHistoryRevoke() {
        AuthContext.set(manager());
        LineScoreRecordEntity old = new LineScoreRecordEntity();
        old.setId("r1");
        old.setStatYear(2025);
        old.setLineId("line_tech");
        old.setStatus(1);
        when(scoreMapper.selectById("r1")).thenReturn(old);
        ScoreRevokeDTO dto = new ScoreRevokeDTO();
        dto.setRecordId("r1");
        dto.setReason("重复记录");
        BizException history = assertThrows(BizException.class, () -> scoreService.revoke(dto));
        assertEquals(ErrorCode.NO_PERMISSION.getCode(), history.getCode());
        assertEquals("历史年度记录只读，不可撤销", history.getMessage());
        verify(scoreMapper, never()).update(any(), any());

        old.setStatYear(LocalDateTime.now().getYear());
        when(lineMapper.selectById("line_tech")).thenReturn(line("line_tech", "技术条线", null));
        when(scoreMapper.update(any(), any())).thenReturn(1);
        scoreService.revoke(dto);
        verify(scoreMapper).update(any(), any());
    }

    @Test
    @DisplayName("规则配置：权重和不为 100 / 基础分超 2 位 / 辅助项重复均 1001")
    void shouldValidateSettingSave() {
        AuthContext.set(manager());
        SettingSaveDTO dto = new SettingSaveDTO();
        dto.setSubjectiveWeight(60);
        dto.setObjectiveWeight(50);
        dto.setObjectiveBaseScore(BigDecimal.ZERO);
        dto.setTieMode("COMPETITION");
        dto.setTieBreakers(Collections.singletonList("RECENT_RECORD_TIME"));
        BizException sum = assertThrows(BizException.class, () -> settingServiceImpl.save(dto));
        assertEquals("主观权重与客观权重之和必须为 100", sum.getMessage());

        dto.setSubjectiveWeight(50);
        dto.setObjectiveBaseScore(new BigDecimal("50.555"));
        BizException scale = assertThrows(BizException.class, () -> settingServiceImpl.save(dto));
        assertEquals("客观基础分最多保留 2 位小数", scale.getMessage());

        dto.setObjectiveBaseScore(new BigDecimal("50.50"));
        dto.setTieBreakers(Arrays.asList("RECENT_RECORD_TIME", "RECENT_RECORD_TIME"));
        BizException repeated = assertThrows(BizException.class, () -> settingServiceImpl.save(dto));
        assertEquals("同分辅助排序项不能重复", repeated.getMessage());

        dto.setTieBreakers(Collections.singletonList("RECENT_RECORD_TIME"));
        dto.setRankingMode("BAD");
        BizException mode = assertThrows(BizException.class, () -> settingServiceImpl.save(dto));
        assertEquals("综合排名计算方式不合法", mode.getMessage());
    }

    @Test
    @DisplayName("主观评价排名：普通成员 1003；覆盖不全/重复/越界 1001；允许并列并整体覆盖保存")
    void shouldSaveEvaluationRanks() {
        int year = LocalDate.now().getYear();
        when(settingService.parseYear(any())).thenReturn(year);
        EvaluationRankSaveDTO dto = new EvaluationRankSaveDTO();
        EvaluationRankSaveDTO.Item i1 = new EvaluationRankSaveDTO.Item();
        i1.setPersonId("p1");
        i1.setRankNo(1);
        EvaluationRankSaveDTO.Item i2 = new EvaluationRankSaveDTO.Item();
        i2.setPersonId("p2");
        i2.setRankNo(1);
        dto.setItems(new ArrayList<>(Arrays.asList(i1, i2)));

        AuthContext.set(member("p1"));
        BizException forbidden = assertThrows(BizException.class, () -> evaluationService.saveRanks(dto));
        assertEquals(ErrorCode.NO_PERMISSION.getCode(), forbidden.getCode());

        AuthContext.set(manager());
        EvaluationRankSaveDTO missing = new EvaluationRankSaveDTO();
        missing.setItems(new ArrayList<>(Collections.singletonList(i1)));
        BizException notAll = assertThrows(BizException.class, () -> evaluationService.saveRanks(missing));
        assertEquals("请为全部参评成员设置名次", notAll.getMessage());

        EvaluationRankSaveDTO invalid = new EvaluationRankSaveDTO();
        EvaluationRankSaveDTO.Item bad = new EvaluationRankSaveDTO.Item();
        bad.setPersonId("p2");
        bad.setRankNo(3);
        invalid.setItems(new ArrayList<>(Arrays.asList(i1, bad)));
        BizException range = assertThrows(BizException.class, () -> evaluationService.saveRanks(invalid));
        assertEquals("名次须为 1~2 的整数", range.getMessage());

        evaluationService.saveRanks(dto);
        verify(rankMapper).delete(any());
        ArgumentCaptor<LineEvalRankEntity> captor = ArgumentCaptor.forClass(LineEvalRankEntity.class);
        verify(rankMapper, org.mockito.Mockito.atLeastOnce()).insert(captor.capture());
        assertEquals(2, captor.getAllValues().size());
        assertEquals(Integer.valueOf(1), captor.getAllValues().get(0).getRankNo());
        assertEquals(Integer.valueOf(1), captor.getAllValues().get(1).getRankNo());
        assertEquals("YEAR", captor.getAllValues().get(0).getPeriodType());
        assertEquals(Integer.valueOf(0), captor.getAllValues().get(0).getPeriodNo());

        when(settingService.parseYear(any())).thenReturn(year - 1);
        BizException past = assertThrows(BizException.class, () -> evaluationService.saveRanks(dto));
        assertEquals("仅可保存当前周期的成员排名", past.getMessage());
    }

    // ------------------------------------------------------------------ 构造工具

    private static AuthUser manager() {
        return AuthTestSupport.allScopeUser();
    }

    private static AuthUser member(String personId) {
        AuthUser user = new AuthUser();
        user.setUserId("uid-member");
        user.setUsername("member01");
        user.setPersonId(personId);
        user.setDataScope(DataScopeEnum.OWN);
        user.setRoles(new ArrayList<>(Collections.singletonList(
                new RoleBriefVO("role_member", RoleEnum.MEMBER.getCode(), "团队成员"))));
        return user;
    }

    private static AuthUser teamLeader(String personId) {
        AuthUser user = new AuthUser();
        user.setUserId("uid-leader");
        user.setUsername("leader01");
        user.setPersonId(personId);
        user.setDataScope(DataScopeEnum.ALL);
        user.setRoles(new ArrayList<>(Collections.singletonList(
                new RoleBriefVO("role_team_leader", RoleEnum.TEAM_LEADER.getCode(), "团队负责人"))));
        return user;
    }

    private static PersonVO person(String id, Integer status) {
        return person(id, status, PersonTypeEnum.SELF.getCode());
    }

    private static PersonVO person(String id, Integer status, Integer personType) {
        PersonVO p = new PersonVO();
        p.setPersonId(id);
        p.setPersonName("测试-" + id);
        p.setStatus(status);
        p.setPersonType(personType);
        return p;
    }

    private static LineEntity line(String id, String name, String leaderId) {
        LineEntity line = new LineEntity();
        line.setId(id);
        line.setLineName(name);
        line.setLeaderPersonId(leaderId);
        line.setIsDeleted(0);
        line.setCreatedAt(LocalDateTime.of(2026, 1, 1, 0, 0));
        return line;
    }
}
