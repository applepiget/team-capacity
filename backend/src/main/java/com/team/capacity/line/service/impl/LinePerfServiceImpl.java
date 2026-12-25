package com.team.capacity.line.service.impl;

import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.team.capacity.auth.context.AuthUser;
import com.team.capacity.common.exception.BizException;
import com.team.capacity.common.exception.ErrorCode;
import com.team.capacity.common.id.IdGenerator;
import com.team.capacity.line.dto.LinePerfQueryDTO;
import com.team.capacity.line.dto.LinePerfSaveDTO;
import com.team.capacity.line.entity.LineEntity;
import com.team.capacity.line.entity.LineIndicatorEntity;
import com.team.capacity.line.entity.LineScoreRuleEntity;
import com.team.capacity.line.mapper.LineIndicatorMapper;
import com.team.capacity.line.mapper.LineMapper;
import com.team.capacity.line.mapper.LineScoreRuleMapper;
import com.team.capacity.line.service.LinePerfService;
import com.team.capacity.line.service.LineSettingService;
import com.team.capacity.line.support.LineAccessSupport;
import com.team.capacity.line.vo.LinePerfIndicatorVO;
import com.team.capacity.line.vo.LinePerfRuleVO;
import com.team.capacity.line.vo.LinePerfVO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 条线绩效指标与积分规则实现：按「条线 + 年度」独立保存，仅作展示与人工加减分参考。
 *
 * <p>读取全员可见；保存仅系统管理员且仅当前年度，整体覆盖（先删后插）。</p>
 */
@Slf4j
@Service
public class LinePerfServiceImpl implements LinePerfService {

    /** 单条线单年度绩效指标上限 */
    private static final int MAX_INDICATORS = 10;

    /** 单条线单年度积分规则上限 */
    private static final int MAX_RULES = 10;

    private static final int MAX_NAME_LEN = 30;

    private static final int MAX_TARGET_LEN = 50;

    private static final int MAX_DESC_LEN = 200;

    private final LineIndicatorMapper indicatorMapper;

    private final LineScoreRuleMapper ruleMapper;

    private final LineMapper lineMapper;

    private final LineSettingService settingService;

    private final LineAccessSupport accessSupport;

    public LinePerfServiceImpl(LineIndicatorMapper indicatorMapper, LineScoreRuleMapper ruleMapper,
                               LineMapper lineMapper, LineSettingService settingService,
                               LineAccessSupport accessSupport) {
        this.indicatorMapper = indicatorMapper;
        this.ruleMapper = ruleMapper;
        this.lineMapper = lineMapper;
        this.settingService = settingService;
        this.accessSupport = accessSupport;
    }

    @Override
    public LinePerfVO get(LinePerfQueryDTO dto) {
        int year = settingService.parseYear(dto == null ? null : dto.getYear());
        String lineId = dto == null ? null : StrUtil.trimToNull(dto.getLineId());
        if (lineId == null) {
            throw new BizException(ErrorCode.PARAM_INVALID, "请选择条线");
        }
        LineEntity line = lineMapper.selectById(lineId);
        if (line == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "条线不存在，请刷新");
        }
        return getByYear(year, lineId);
    }

    @Override
    public LinePerfVO getByYear(int year, String lineId) {
        LinePerfVO vo = new LinePerfVO();
        vo.setLineId(lineId);
        vo.setStatYear(year);
        vo.setReadonly(year != currentYear());
        List<LineIndicatorEntity> indicators = indicatorMapper.selectList(
                Wrappers.<LineIndicatorEntity>lambdaQuery()
                        .eq(LineIndicatorEntity::getLineId, lineId)
                        .eq(LineIndicatorEntity::getStatYear, year)
                        .orderByAsc(LineIndicatorEntity::getSortNo)
                        .orderByAsc(LineIndicatorEntity::getId));
        if (indicators != null) {
            for (LineIndicatorEntity row : indicators) {
                LinePerfIndicatorVO item = new LinePerfIndicatorVO();
                item.setIndicatorName(row.getIndicatorName());
                item.setTargetText(row.getTargetText());
                item.setDescription(row.getDescription());
                vo.getIndicators().add(item);
            }
        }
        List<LineScoreRuleEntity> rules = ruleMapper.selectList(
                Wrappers.<LineScoreRuleEntity>lambdaQuery()
                        .eq(LineScoreRuleEntity::getLineId, lineId)
                        .eq(LineScoreRuleEntity::getStatYear, year)
                        .orderByAsc(LineScoreRuleEntity::getSortNo)
                        .orderByAsc(LineScoreRuleEntity::getId));
        if (rules != null) {
            for (LineScoreRuleEntity row : rules) {
                LinePerfRuleVO item = new LinePerfRuleVO();
                item.setRuleName(row.getRuleName());
                item.setRuleDesc(row.getRuleDesc());
                vo.getRules().add(item);
            }
        }
        return vo;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public LinePerfVO save(LinePerfSaveDTO dto) {
        AuthUser user = accessSupport.requireLogin();
        accessSupport.requireManager(user);
        int current = currentYear();
        int year = settingService.parseYear(dto == null ? null : dto.getYear());
        if (year != current) {
            throw new BizException(ErrorCode.PARAM_INVALID, "仅可修改当前年度的绩效指标与积分规则");
        }
        String lineId = dto == null ? null : StrUtil.trimToNull(dto.getLineId());
        if (lineId == null) {
            throw new BizException(ErrorCode.PARAM_INVALID, "请选择条线");
        }
        LineEntity line = lineMapper.selectById(lineId);
        if (line == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "条线不存在，请刷新");
        }
        if (Integer.valueOf(1).equals(line.getIsDeleted())) {
            throw new BizException(ErrorCode.PARAM_INVALID, "条线已删除，无法配置绩效指标与积分规则");
        }

        List<LinePerfSaveDTO.IndicatorItem> indicators = dto.getIndicators() == null
                ? new ArrayList<>() : dto.getIndicators();
        List<LinePerfSaveDTO.RuleItem> rules = dto.getRules() == null
                ? new ArrayList<>() : dto.getRules();
        if (indicators.size() > MAX_INDICATORS) {
            throw new BizException(ErrorCode.PARAM_INVALID, "绩效指标最多配置 " + MAX_INDICATORS + " 条");
        }
        if (rules.size() > MAX_RULES) {
            throw new BizException(ErrorCode.PARAM_INVALID, "积分规则最多配置 " + MAX_RULES + " 条");
        }

        // 校验指标：名称必填且不重名，目标值与口径选填
        List<LineIndicatorEntity> indicatorRows = new ArrayList<>();
        Set<String> indicatorNames = new HashSet<>();
        int sortNo = 10;
        for (LinePerfSaveDTO.IndicatorItem item : indicators) {
            if (item == null) {
                throw new BizException(ErrorCode.PARAM_INVALID, "绩效指标内容不能为空");
            }
            String name = StrUtil.trimToNull(item.getIndicatorName());
            if (name == null || name.length() > MAX_NAME_LEN) {
                throw new BizException(ErrorCode.PARAM_INVALID,
                        "绩效指标名称须为 1–" + MAX_NAME_LEN + " 个字符");
            }
            if (!indicatorNames.add(name)) {
                throw new BizException(ErrorCode.PARAM_INVALID, "绩效指标名称不能重复：" + name);
            }
            String target = StrUtil.trimToNull(item.getTargetText());
            if (target != null && target.length() > MAX_TARGET_LEN) {
                throw new BizException(ErrorCode.PARAM_INVALID,
                        "绩效指标目标值不能超过 " + MAX_TARGET_LEN + " 个字符");
            }
            String desc = StrUtil.trimToNull(item.getDescription());
            if (desc != null && desc.length() > MAX_DESC_LEN) {
                throw new BizException(ErrorCode.PARAM_INVALID,
                        "绩效指标口径说明不能超过 " + MAX_DESC_LEN + " 个字符");
            }
            LineIndicatorEntity row = new LineIndicatorEntity();
            row.setId(IdGenerator.nextId());
            row.setLineId(lineId);
            row.setStatYear(year);
            row.setIndicatorName(name);
            row.setTargetText(target);
            row.setDescription(desc);
            row.setSortNo(sortNo);
            indicatorRows.add(row);
            sortNo += 10;
        }

        // 校验规则：名称与说明均必填且名称不重名
        List<LineScoreRuleEntity> ruleRows = new ArrayList<>();
        Set<String> ruleNames = new HashSet<>();
        sortNo = 10;
        for (LinePerfSaveDTO.RuleItem item : rules) {
            if (item == null) {
                throw new BizException(ErrorCode.PARAM_INVALID, "积分规则内容不能为空");
            }
            String name = StrUtil.trimToNull(item.getRuleName());
            if (name == null || name.length() > MAX_NAME_LEN) {
                throw new BizException(ErrorCode.PARAM_INVALID,
                        "积分规则名称须为 1–" + MAX_NAME_LEN + " 个字符");
            }
            if (!ruleNames.add(name)) {
                throw new BizException(ErrorCode.PARAM_INVALID, "积分规则名称不能重复：" + name);
            }
            String desc = StrUtil.trimToNull(item.getRuleDesc());
            if (desc == null || desc.length() > MAX_DESC_LEN) {
                throw new BizException(ErrorCode.PARAM_INVALID,
                        "积分规则说明须为 1–" + MAX_DESC_LEN + " 个字符");
            }
            LineScoreRuleEntity row = new LineScoreRuleEntity();
            row.setId(IdGenerator.nextId());
            row.setLineId(lineId);
            row.setStatYear(year);
            row.setRuleName(name);
            row.setRuleDesc(desc);
            row.setSortNo(sortNo);
            ruleRows.add(row);
            sortNo += 10;
        }

        LocalDateTime now = LocalDateTime.now();
        String operator = user.getUserId();
        // 整体覆盖：先删本年度本线配置，再按入参顺序插入
        indicatorMapper.delete(Wrappers.<LineIndicatorEntity>lambdaQuery()
                .eq(LineIndicatorEntity::getLineId, lineId)
                .eq(LineIndicatorEntity::getStatYear, year));
        ruleMapper.delete(Wrappers.<LineScoreRuleEntity>lambdaQuery()
                .eq(LineScoreRuleEntity::getLineId, lineId)
                .eq(LineScoreRuleEntity::getStatYear, year));
        for (LineIndicatorEntity row : indicatorRows) {
            row.setCreatedAt(now);
            row.setUpdatedAt(now);
            row.setCreatedBy(operator);
            row.setUpdatedBy(operator);
            indicatorMapper.insert(row);
        }
        for (LineScoreRuleEntity row : ruleRows) {
            row.setCreatedAt(now);
            row.setUpdatedAt(now);
            row.setCreatedBy(operator);
            row.setUpdatedBy(operator);
            ruleMapper.insert(row);
        }
        log.info("保存条线绩效指标与积分规则 year={} lineId={} indicators={} rules={} operator={}",
                year, lineId, indicatorRows.size(), ruleRows.size(), operator);
        return getByYear(year, lineId);
    }

    /** 当前自然年（沿用全局时间口径）。 */
    private int currentYear() {
        return LocalDate.now().getYear();
    }
}
