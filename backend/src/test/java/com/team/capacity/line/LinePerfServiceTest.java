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
import com.team.capacity.line.dto.LinePerfQueryDTO;
import com.team.capacity.line.dto.LinePerfSaveDTO;
import com.team.capacity.line.entity.LineEntity;
import com.team.capacity.line.entity.LineIndicatorEntity;
import com.team.capacity.line.entity.LineScoreRuleEntity;
import com.team.capacity.line.mapper.LineIndicatorMapper;
import com.team.capacity.line.mapper.LineMapper;
import com.team.capacity.line.mapper.LineScoreRuleMapper;
import com.team.capacity.line.service.LineSettingService;
import com.team.capacity.line.service.impl.LinePerfServiceImpl;
import com.team.capacity.line.support.LineAccessSupport;
import com.team.capacity.line.vo.LinePerfVO;
import com.team.capacity.person.service.PersonQueryService;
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

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 条线绩效指标与积分规则服务单测：年度只读、权限、删除条线、数量与字段校验、整体覆盖保存。
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
@DisplayName("M-08 条线绩效指标与积分规则")
class LinePerfServiceTest {

    @Mock
    private LineIndicatorMapper indicatorMapper;
    @Mock
    private LineScoreRuleMapper ruleMapper;
    @Mock
    private LineMapper lineMapper;
    @Mock
    private LineSettingService settingService;
    @Mock
    private AccountRoleQueryService accountRoleQueryService;
    @Mock
    private PersonQueryService personQueryService;

    private LinePerfServiceImpl service;

    private final int currentYear = LocalDate.now().getYear();

    @BeforeAll
    static void initEntityCaches() {
        AuthTestSupport.initEntityCaches();
        register(LineEntity.class, "com.team.capacity.line.mapper.LineMapper");
        register(LineIndicatorEntity.class, "com.team.capacity.line.mapper.LineIndicatorMapper");
        register(LineScoreRuleEntity.class, "com.team.capacity.line.mapper.LineScoreRuleMapper");
    }

    private static void register(Class<?> cls, String namespace) {
        MybatisConfiguration conf = new MybatisConfiguration();
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(conf, "");
        assistant.setCurrentNamespace(namespace);
        TableInfoHelper.initTableInfo(assistant, cls);
    }

    @BeforeEach
    void setUp() {
        service = new LinePerfServiceImpl(indicatorMapper, ruleMapper, lineMapper,
                settingService, new LineAccessSupport(accountRoleQueryService, personQueryService));
        when(settingService.parseYear(any())).thenAnswer(inv -> {
            Object raw = inv.getArgument(0);
            return raw == null ? currentYear : ((Integer) raw);
        });
        LineEntity line = new LineEntity();
        line.setId("line_tech");
        line.setLineName("技术");
        line.setIsDeleted(0);
        when(lineMapper.selectById("line_tech")).thenReturn(line);
    }

    @AfterEach
    void tearDown() {
        AuthContext.clear();
    }

    @Test
    @DisplayName("读取：历史年度只读、当前年度可编辑；缺条线 1001；条线不存在 1004")
    void shouldReadAndMarkReadonly() {
        when(indicatorMapper.selectList(any())).thenReturn(Collections.singletonList(indicator("技术产出", "≥2 项", "按季度统计")));
        when(ruleMapper.selectList(any())).thenReturn(Collections.emptyList());

        LinePerfQueryDTO dto = new LinePerfQueryDTO();
        dto.setLineId("line_tech");
        dto.setYear(currentYear);
        LinePerfVO current = service.get(dto);
        assertEquals(Boolean.FALSE, current.getReadonly());
        assertEquals(1, current.getIndicators().size());
        assertEquals("技术产出", current.getIndicators().get(0).getIndicatorName());
        assertTrue(current.getRules().isEmpty());

        dto.setYear(currentYear - 1);
        assertEquals(Boolean.TRUE, service.get(dto).getReadonly());

        LinePerfQueryDTO blank = new LinePerfQueryDTO();
        BizException noLine = assertThrows(BizException.class, () -> service.get(blank));
        assertEquals(ErrorCode.PARAM_INVALID.getCode(), noLine.getCode());

        LinePerfQueryDTO missing = new LinePerfQueryDTO();
        missing.setLineId("line_none");
        BizException notFound = assertThrows(BizException.class, () -> service.get(missing));
        assertEquals(ErrorCode.NOT_FOUND.getCode(), notFound.getCode());
    }

    @Test
    @DisplayName("保存权限：普通成员 1003；历史年度 1001；已删除条线 1001")
    void shouldRejectIllegalSave() {
        LinePerfSaveDTO dto = saveDTO(currentYear);

        AuthContext.set(member());
        BizException forbidden = assertThrows(BizException.class, () -> service.save(dto));
        assertEquals(ErrorCode.NO_PERMISSION.getCode(), forbidden.getCode());

        AuthContext.set(manager());
        dto.setYear(currentYear - 1);
        BizException past = assertThrows(BizException.class, () -> service.save(dto));
        assertEquals(ErrorCode.PARAM_INVALID.getCode(), past.getCode());
        assertEquals("仅可修改当前年度的绩效指标与积分规则", past.getMessage());

        dto.setYear(currentYear);
        LineEntity deleted = new LineEntity();
        deleted.setId("line_tech");
        deleted.setIsDeleted(1);
        when(lineMapper.selectById("line_tech")).thenReturn(deleted);
        BizException gone = assertThrows(BizException.class, () -> service.save(dto));
        assertEquals(ErrorCode.PARAM_INVALID.getCode(), gone.getCode());
        assertEquals("条线已删除，无法配置绩效指标与积分规则", gone.getMessage());
    }

    @Test
    @DisplayName("保存校验：指标超 10 条、重名、规则说明为空均 1001")
    void shouldValidateItems() {
        AuthContext.set(manager());
        LinePerfSaveDTO dto = saveDTO(currentYear);

        List<LinePerfSaveDTO.IndicatorItem> many = new ArrayList<>();
        for (int i = 0; i < 11; i++) {
            LinePerfSaveDTO.IndicatorItem item = new LinePerfSaveDTO.IndicatorItem();
            item.setIndicatorName("指标" + i);
            many.add(item);
        }
        dto.setIndicators(many);
        BizException tooMany = assertThrows(BizException.class, () -> service.save(dto));
        assertEquals("绩效指标最多配置 10 条", tooMany.getMessage());

        dto.setIndicators(Arrays.asList(indicatorItem("技术产出"), indicatorItem("技术产出")));
        dto.setRules(Collections.emptyList());
        BizException dup = assertThrows(BizException.class, () -> service.save(dto));
        assertEquals("绩效指标名称不能重复：技术产出", dup.getMessage());

        dto.setIndicators(Collections.singletonList(indicatorItem("技术产出")));
        LinePerfSaveDTO.RuleItem rule = new LinePerfSaveDTO.RuleItem();
        rule.setRuleName("超额完成");
        rule.setRuleDesc("  ");
        dto.setRules(Collections.singletonList(rule));
        BizException blankDesc = assertThrows(BizException.class, () -> service.save(dto));
        assertEquals("积分规则说明须为 1–200 个字符", blankDesc.getMessage());
    }

    @Test
    @DisplayName("保存：整体覆盖（先删后插），按录入顺序写入排序号并返回最新配置")
    void shouldReplaceAndReturn() {
        AuthContext.set(manager());
        LinePerfSaveDTO dto = saveDTO(currentYear);
        LinePerfSaveDTO.IndicatorItem second = indicatorItem("协作贡献");
        second.setTargetText("  协助 ≥1 次  ");
        dto.setIndicators(Arrays.asList(indicatorItem("技术产出"), second));

        LinePerfVO result = service.save(dto);

        verify(indicatorMapper).delete(any());
        verify(ruleMapper).delete(any());
        ArgumentCaptor<LineIndicatorEntity> indicatorCaptor = ArgumentCaptor.forClass(LineIndicatorEntity.class);
        verify(indicatorMapper, atLeastOnce()).insert(indicatorCaptor.capture());
        List<LineIndicatorEntity> inserted = indicatorCaptor.getAllValues();
        assertEquals(2, inserted.size());
        assertEquals("line_tech", inserted.get(0).getLineId());
        assertEquals(currentYear, inserted.get(0).getStatYear());
        assertEquals(Integer.valueOf(10), inserted.get(0).getSortNo());
        assertEquals(Integer.valueOf(20), inserted.get(1).getSortNo());
        assertEquals("协助 ≥1 次", inserted.get(1).getTargetText());

        ArgumentCaptor<LineScoreRuleEntity> ruleCaptor = ArgumentCaptor.forClass(LineScoreRuleEntity.class);
        verify(ruleMapper, atLeastOnce()).insert(ruleCaptor.capture());
        assertEquals(1, ruleCaptor.getAllValues().size());
        assertEquals("超额完成", ruleCaptor.getValue().getRuleName());
        assertEquals(Integer.valueOf(10), ruleCaptor.getValue().getSortNo());

        // 保存后再读取：mock selectList 返回空（不模拟数据库），仅确认返回体年度与只读标识
        assertEquals(currentYear, result.getStatYear());
        assertEquals(Boolean.FALSE, result.getReadonly());
    }

    // ------------------------------------------------------------------ 构造工具

    private LinePerfSaveDTO saveDTO(int year) {
        LinePerfSaveDTO dto = new LinePerfSaveDTO();
        dto.setLineId("line_tech");
        dto.setYear(year);
        LinePerfSaveDTO.IndicatorItem item = indicatorItem("技术产出");
        item.setTargetText("≥2 项");
        item.setDescription("按季度统计交付物数量");
        dto.setIndicators(new ArrayList<>(Collections.singletonList(item)));
        LinePerfSaveDTO.RuleItem rule = new LinePerfSaveDTO.RuleItem();
        rule.setRuleName("超额完成");
        rule.setRuleDesc("每超额 1 项 +1 分，单月上限 +4 分");
        dto.setRules(new ArrayList<>(Collections.singletonList(rule)));
        return dto;
    }

    private LinePerfSaveDTO.IndicatorItem indicatorItem(String name) {
        LinePerfSaveDTO.IndicatorItem item = new LinePerfSaveDTO.IndicatorItem();
        item.setIndicatorName(name);
        return item;
    }

    private LineIndicatorEntity indicator(String name, String target, String desc) {
        LineIndicatorEntity row = new LineIndicatorEntity();
        row.setId("ind_1");
        row.setLineId("line_tech");
        row.setStatYear(currentYear);
        row.setIndicatorName(name);
        row.setTargetText(target);
        row.setDescription(desc);
        row.setSortNo(10);
        row.setCreatedAt(LocalDateTime.now());
        row.setUpdatedAt(LocalDateTime.now());
        return row;
    }

    private AuthUser manager() {
        return AuthTestSupport.allScopeUser();
    }

    private AuthUser member() {
        AuthUser user = new AuthUser();
        user.setUserId("uid-member");
        user.setUsername("member01");
        user.setPersonId("p1");
        user.setDataScope(DataScopeEnum.OWN);
        user.setRoles(new ArrayList<>(Collections.singletonList(
                new RoleBriefVO("role_member", RoleEnum.MEMBER.getCode(), "团队成员"))));
        return user;
    }
}
