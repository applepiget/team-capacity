package com.team.capacity.line.service.impl;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.team.capacity.auth.context.AuthUser;
import com.team.capacity.common.exception.BizException;
import com.team.capacity.common.exception.ErrorCode;
import com.team.capacity.common.id.IdGenerator;
import com.team.capacity.line.dto.SettingSaveDTO;
import com.team.capacity.line.entity.LineSettingEntity;
import com.team.capacity.line.enums.LineRankingModeEnum;
import com.team.capacity.line.enums.TieBreakerEnum;
import com.team.capacity.line.enums.TieModeEnum;
import com.team.capacity.line.mapper.LineEvaluationMapper;
import com.team.capacity.line.mapper.LineScoreRecordMapper;
import com.team.capacity.line.mapper.LineSettingMapper;
import com.team.capacity.line.service.LineSettingService;
import com.team.capacity.line.support.LineAccessSupport;
import com.team.capacity.line.support.LineConstants;
import com.team.capacity.line.support.LineTexts;
import com.team.capacity.line.vo.SettingVO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/**
 * 年度评分与排名规则实现：每年度 1 份配置；当前年度首次读取/保存时初始化，历史年度只读。
 */
@Slf4j
@Service
public class LineSettingServiceImpl implements LineSettingService {

    private final LineSettingMapper settingMapper;

    private final LineEvaluationMapper evaluationMapper;

    private final LineScoreRecordMapper scoreRecordMapper;

    private final LineAccessSupport accessSupport;

    public LineSettingServiceImpl(LineSettingMapper settingMapper, LineEvaluationMapper evaluationMapper,
                                  LineScoreRecordMapper scoreRecordMapper, LineAccessSupport accessSupport) {
        this.settingMapper = settingMapper;
        this.evaluationMapper = evaluationMapper;
        this.scoreRecordMapper = scoreRecordMapper;
        this.accessSupport = accessSupport;
    }

    @Override
    public int parseYear(Integer yearRaw) {
        int current = currentYear();
        if (yearRaw == null) {
            return current;
        }
        if (yearRaw < LineConstants.MIN_YEAR || yearRaw > current) {
            throw new BizException(ErrorCode.PARAM_INVALID,
                    "年度不合法，可选范围为 " + LineConstants.MIN_YEAR + " 至 " + current);
        }
        return yearRaw;
    }

    @Override
    public LineSettingEntity getEntity(int year) {
        return resolve(year, true);
    }

    @Override
    public SettingVO get(Integer yearRaw) {
        return toVO(getEntity(parseYear(yearRaw)));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public SettingVO save(SettingSaveDTO dto) {
        AuthUser user = accessSupport.requireLogin();
        accessSupport.requireManager(user);
        int current = currentYear();
        int year = dto.getYear() == null ? current : parseYear(dto.getYear());
        if (year != current) {
            throw new BizException(ErrorCode.PARAM_INVALID, "仅可修改当前年度配置");
        }

        Integer ws = dto.getSubjectiveWeight();
        Integer wo = dto.getObjectiveWeight();
        if (ws == null || wo == null) {
            throw new BizException(ErrorCode.PARAM_INVALID, "请填写主观权重与客观权重");
        }
        if (ws < 0 || ws > 100 || wo < 0 || wo > 100) {
            throw new BizException(ErrorCode.PARAM_INVALID, "权重须为 0~100 的整数");
        }
        if (ws + wo != 100) {
            throw new BizException(ErrorCode.PARAM_INVALID, "主观权重与客观权重之和必须为 100");
        }
        BigDecimal base = dto.getObjectiveBaseScore();
        if (base == null) {
            throw new BizException(ErrorCode.PARAM_INVALID, "请填写客观基础分");
        }
        if (base.scale() > 2) {
            throw new BizException(ErrorCode.PARAM_INVALID, "客观基础分最多保留 2 位小数");
        }
        if (base.compareTo(BigDecimal.ZERO) < 0 || base.compareTo(new BigDecimal("100.00")) > 0) {
            throw new BizException(ErrorCode.PARAM_INVALID, "客观基础分须为 0.00–100.00");
        }
        base = base.setScale(2, RoundingMode.HALF_UP);

        TieModeEnum mode = TieModeEnum.fromCode(dto.getTieMode());
        if (mode == null) {
            throw new BizException(ErrorCode.PARAM_INVALID, "并列名次方式不合法");
        }
        List<String> codes = dto.getTieBreakers() == null ? new ArrayList<>() : dto.getTieBreakers();
        if (codes.size() > 2) {
            throw new BizException(ErrorCode.PARAM_INVALID, "同分辅助排序项最多配置 2 项");
        }
        Set<TieBreakerEnum> breakers = new LinkedHashSet<>();
        for (String code : codes) {
            TieBreakerEnum item = TieBreakerEnum.fromCode(code == null ? null : code.trim());
            if (item == null) {
                throw new BizException(ErrorCode.PARAM_INVALID, "同分辅助排序项不合法");
            }
            if (!breakers.add(item)) {
                throw new BizException(ErrorCode.PARAM_INVALID, "同分辅助排序项不能重复");
            }
        }

        LineRankingModeEnum rankingMode = dto.getRankingMode() == null || dto.getRankingMode().trim().isEmpty()
                ? LineRankingModeEnum.RANK : LineRankingModeEnum.fromCode(dto.getRankingMode());
        if (rankingMode == null) {
            throw new BizException(ErrorCode.PARAM_INVALID, "综合排名计算方式不合法");
        }

        LocalDateTime now = LocalDateTime.now();
        long exists = settingMapper.selectCount(Wrappers.<LineSettingEntity>lambdaQuery()
                .eq(LineSettingEntity::getStatYear, year));
        if (exists > 0) {
            settingMapper.update(null, Wrappers.<LineSettingEntity>lambdaUpdate()
                    .eq(LineSettingEntity::getStatYear, year)
                    .set(LineSettingEntity::getSubjectiveWeight, ws)
                    .set(LineSettingEntity::getObjectiveWeight, wo)
                    .set(LineSettingEntity::getObjectiveBaseScore, base)
                    .set(LineSettingEntity::getTieMode, mode.name())
                    .set(LineSettingEntity::getTieBreakers, LineTexts.joinBreakers(new ArrayList<>(breakers)))
                    .set(LineSettingEntity::getRankingMode, rankingMode.name())
                    .set(LineSettingEntity::getUpdatedAt, now)
                    .set(LineSettingEntity::getUpdatedBy, user.getUserId()));
        } else {
            LineSettingEntity entity = defaultEntity(year);
            entity.setSubjectiveWeight(ws);
            entity.setObjectiveWeight(wo);
            entity.setObjectiveBaseScore(base);
            entity.setTieMode(mode.name());
            entity.setTieBreakers(LineTexts.joinBreakers(new ArrayList<>(breakers)));
            entity.setRankingMode(rankingMode.name());
            entity.setUpdatedAt(now);
            entity.setUpdatedBy(user.getUserId());
            try {
                settingMapper.insert(entity);
            } catch (DuplicateKeyException e) {
                // 并发首次保存：另一请求已写入，重跑一次更新
                settingMapper.update(null, Wrappers.<LineSettingEntity>lambdaUpdate()
                        .eq(LineSettingEntity::getStatYear, year)
                        .set(LineSettingEntity::getSubjectiveWeight, ws)
                        .set(LineSettingEntity::getObjectiveWeight, wo)
                        .set(LineSettingEntity::getObjectiveBaseScore, base)
                        .set(LineSettingEntity::getTieMode, mode.name())
                        .set(LineSettingEntity::getTieBreakers, LineTexts.joinBreakers(new ArrayList<>(breakers)))
                        .set(LineSettingEntity::getRankingMode, rankingMode.name())
                        .set(LineSettingEntity::getUpdatedAt, now)
                        .set(LineSettingEntity::getUpdatedBy, user.getUserId()));
            }
        }
        log.info("保存条线年度配置 year={} operator={} ws={} wo={} base={} mode={} rankingMode={}",
                year, user.getUserId(), ws, wo, base, mode.name(), rankingMode.name());
        return get(year);
    }

    @Override
    public SettingVO toVO(LineSettingEntity entity) {
        SettingVO vo = new SettingVO();
        vo.setStatYear(entity.getStatYear());
        vo.setSubjectiveWeight(entity.getSubjectiveWeight());
        vo.setObjectiveWeight(entity.getObjectiveWeight());
        vo.setObjectiveBaseScore(entity.getObjectiveBaseScore() == null
                ? BigDecimal.ZERO : entity.getObjectiveBaseScore().setScale(2, RoundingMode.HALF_UP));
        vo.setTieMode(entity.getTieMode());
        TieModeEnum mode = TieModeEnum.fromCode(entity.getTieMode());
        vo.setTieModeDesc(mode == null ? TieModeEnum.COMPETITION.getDesc() : mode.getDesc());
        List<TieBreakerEnum> breakers = LineTexts.parseBreakers(entity.getTieBreakers());
        for (TieBreakerEnum item : breakers) {
            vo.getTieBreakers().add(item.name());
            vo.getTieBreakerDescs().add(item.getDesc());
        }
        LineRankingModeEnum rankingMode = LineRankingModeEnum.fromCode(entity.getRankingMode());
        if (rankingMode == null) {
            rankingMode = LineRankingModeEnum.RANK;
        }
        vo.setRankingMode(rankingMode.name());
        vo.setRankingModeDesc(rankingMode.getDesc());
        vo.setReadonly(entity.getStatYear() != currentYear());
        vo.setFormulaText(LineTexts.formulaText(entity));
        vo.setDimensionRuleSummary(LineTexts.ruleSummary("条线积分", entity));
        vo.setComprehensiveRuleSummary(LineTexts.ruleSummaryComprehensive(entity));
        vo.setAvailableYears(availableYears());
        return vo;
    }

    @Override
    public List<Integer> availableYears() {
        Set<Integer> years = new TreeSet<>();
        years.add(currentYear());
        years.add(LineConstants.MIN_YEAR);
        List<Integer> configured = settingMapper.selectYears();
        if (configured != null) {
            years.addAll(configured);
        }
        List<Integer> evaluated = evaluationMapper.selectYears();
        if (evaluated != null) {
            years.addAll(evaluated);
        }
        List<Integer> scored = scoreRecordMapper.selectYears();
        if (scored != null) {
            years.addAll(scored);
        }
        List<Integer> result = new ArrayList<>();
        for (Integer year : years) {
            if (year != null && year >= LineConstants.MIN_YEAR && year <= currentYear()) {
                result.add(year);
            }
        }
        result.sort((a, b) -> Integer.compare(b, a));
        return result;
    }

    // ------------------------------------------------------------------ 内部方法

    /** 当前自然年（东八区由部署环境保证，沿用全局时间口径）。 */
    private int currentYear() {
        return LocalDate.now().getYear();
    }

    /**
     * 解析配置：已有则返回；否则按上一年度配置或默认值新建。
     *
     * @param year              年度
     * @param persistIfCurrent  当前年度首次读取时是否落库
     * @return 配置实体
     */
    private LineSettingEntity resolve(int year, boolean persistIfCurrent) {
        LineSettingEntity row = settingMapper.selectOne(Wrappers.<LineSettingEntity>lambdaQuery()
                .eq(LineSettingEntity::getStatYear, year));
        if (row != null) {
            return row;
        }
        LineSettingEntity entity = defaultEntity(year);
        LineSettingEntity prev = settingMapper.selectOne(Wrappers.<LineSettingEntity>lambdaQuery()
                .eq(LineSettingEntity::getStatYear, year - 1));
        if (prev != null) {
            entity.setSubjectiveWeight(prev.getSubjectiveWeight());
            entity.setObjectiveWeight(prev.getObjectiveWeight());
            entity.setObjectiveBaseScore(prev.getObjectiveBaseScore());
            entity.setTieMode(prev.getTieMode());
            entity.setTieBreakers(prev.getTieBreakers());
            entity.setRankingMode(prev.getRankingMode());
        }
        if (persistIfCurrent && year == currentYear()) {
            try {
                settingMapper.insert(entity);
            } catch (DuplicateKeyException e) {
                LineSettingEntity again = settingMapper.selectOne(Wrappers.<LineSettingEntity>lambdaQuery()
                        .eq(LineSettingEntity::getStatYear, year));
                if (again != null) {
                    return again;
                }
            }
        }
        return entity;
    }

    /** 默认配置：50/50、基础分 0.00、COMPETITION、[RECENT_RECORD_TIME]。 */
    private LineSettingEntity defaultEntity(int year) {
        LineSettingEntity entity = new LineSettingEntity();
        entity.setId(IdGenerator.nextId());
        entity.setStatYear(year);
        entity.setSubjectiveWeight(LineConstants.DEFAULT_SUBJECTIVE_WEIGHT);
        entity.setObjectiveWeight(LineConstants.DEFAULT_OBJECTIVE_WEIGHT);
        entity.setObjectiveBaseScore(BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP));
        entity.setTieMode(LineConstants.DEFAULT_TIE_MODE);
        entity.setTieBreakers(LineConstants.DEFAULT_TIE_BREAKERS);
        entity.setRankingMode(LineConstants.DEFAULT_RANKING_MODE);
        entity.setCreatedAt(LocalDateTime.now());
        entity.setUpdatedAt(entity.getCreatedAt());
        return entity;
    }
}
