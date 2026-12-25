package com.team.capacity.config.service.impl;

import com.team.capacity.auth.context.AuthContext;
import com.team.capacity.common.exception.BizException;
import com.team.capacity.common.exception.ErrorCode;
import com.team.capacity.config.converter.SettingConverter;
import com.team.capacity.config.domain.SettingDefaults;
import com.team.capacity.config.domain.SettingSnapshot;
import com.team.capacity.config.dto.SettingSaveDTO;
import com.team.capacity.config.entity.SettingEntity;
import com.team.capacity.config.mapper.SettingMapper;
import com.team.capacity.config.service.SettingWriteService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;

/**
 * 配置写实现：单行表，主键固定为 1；唯一键兜底并发初始化。
 */
@Slf4j
@Service
public class SettingWriteServiceImpl implements SettingWriteService {

    private final SettingMapper settingMapper;

    public SettingWriteServiceImpl(SettingMapper settingMapper) {
        this.settingMapper = settingMapper;
    }

    @Override
    public SettingSnapshot ensureInitialized() {
        SettingEntity row = settingMapper.selectById(SettingDefaults.SINGLETON_ID);
        if (row != null) {
            return SettingConverter.toSnapshot(row);
        }
        return SettingConverter.toSnapshot(createDefaultRow());
    }

    @Override
    public SettingSnapshot save(SettingSaveDTO saveDTO) {
        BigDecimal saturationFactor = normalizeFactor(saveDTO.getSaturationFactor());
        int onlineExcluded = normalizeOnlineExcluded(saveDTO.getOnlineExcluded());
        int nearDays = normalizeNearDays(saveDTO.getNearDays());

        // 先保证行存在：首次保存（库里还没有配置行）也要能落库，而不是报 1005
        ensureInitialized();
        SettingEntity row = settingMapper.selectById(SettingDefaults.SINGLETON_ID);
        if (row == null) {
            // ensureInitialized 已保证存在；走到这里说明并发删除等异常情况
            throw new BizException(ErrorCode.SYSTEM_ERROR, "配置读取失败，请重试");
        }
        row.setSaturationFactor(saturationFactor);
        row.setOnlineExcluded(onlineExcluded);
        row.setNearDays(nearDays);
        row.setUpdatedAt(LocalDateTime.now());
        row.setUpdatedBy(AuthContext.currentUserId());
        settingMapper.updateById(row);
        log.info("保存配置，operator={}, factor={}, onlineExcluded={}, nearDays={}",
                row.getUpdatedBy(), saturationFactor, onlineExcluded, nearDays);
        return SettingConverter.toSnapshot(row);
    }

    /**
     * 插入默认配置行。
     *
     * <p>并发下后到的插入会撞主键：吞掉后重查对方写的行。不加重试循环、不加分布式锁 ——
     * 主键约束已经是这道并发的最终防线，加锁只会引入新的失败模式。</p>
     *
     * @return 已存在的或刚插入的配置行
     */
    private SettingEntity createDefaultRow() {
        LocalDateTime now = LocalDateTime.now();
        String operator = AuthContext.currentUserId();
        SettingEntity entity = new SettingEntity();
        entity.setId(SettingDefaults.SINGLETON_ID);
        entity.setSaturationFactor(SettingDefaults.DEFAULT_SATURATION_FACTOR);
        entity.setOnlineExcluded(SettingDefaults.DEFAULT_ONLINE_EXCLUDED);
        entity.setNearDays(SettingDefaults.DEFAULT_NEAR_DAYS);
        entity.setCreatedAt(now);
        entity.setUpdatedAt(now);
        entity.setCreatedBy(operator);
        entity.setUpdatedBy(operator);
        try {
            settingMapper.insert(entity);
            log.info("配置懒初始化写入默认值，operator={}, factor={}, onlineExcluded={}, nearDays={}",
                    operator, entity.getSaturationFactor(), entity.getOnlineExcluded(), entity.getNearDays());
            return entity;
        } catch (DuplicateKeyException e) {
            log.info("配置并发初始化命中主键冲突，改读已存在行");
            SettingEntity existing = settingMapper.selectById(SettingDefaults.SINGLETON_ID);
            if (existing == null) {
                throw new BizException(ErrorCode.SYSTEM_ERROR, "配置初始化失败，请重试");
            }
            return existing;
        }
    }

    private BigDecimal normalizeFactor(BigDecimal rawFactor) {
        if (rawFactor == null) {
            throw new BizException(ErrorCode.PARAM_INVALID, "饱和度系数不能为空");
        }
        // 小数位先判：1.234 既不是越界也不是合法值，单独提示「最多两位小数」比提示区间更好懂
        BigDecimal stripped = rawFactor.stripTrailingZeros();
        if (stripped.scale() > SettingDefaults.MAX_FACTOR_SCALE) {
            throw new BizException(ErrorCode.PARAM_INVALID, "饱和度系数最多两位小数");
        }
        if (rawFactor.compareTo(SettingDefaults.MIN_SATURATION_FACTOR) < 0
                || rawFactor.compareTo(SettingDefaults.MAX_SATURATION_FACTOR) > 0) {
            throw new BizException(ErrorCode.PARAM_INVALID, "饱和度系数需在 0.50 ~ 3.00 之间");
        }
        // 统一按两位小数落库，保证读回来的值位数稳定（1.20 不变成 1.2）
        return rawFactor.setScale(SettingDefaults.MAX_FACTOR_SCALE, RoundingMode.HALF_UP);
    }

    private int normalizeOnlineExcluded(Integer rawOnlineExcluded) {
        if (rawOnlineExcluded == null) {
            throw new BizException(ErrorCode.PARAM_INVALID, "已投产任务是否移出已排期不能为空");
        }
        if (rawOnlineExcluded != 0 && rawOnlineExcluded != 1) {
            throw new BizException(ErrorCode.PARAM_INVALID, "已投产任务是否移出已排期只能是 0 或 1");
        }
        return rawOnlineExcluded;
    }

    private int normalizeNearDays(Integer rawNearDays) {
        if (rawNearDays == null) {
            throw new BizException(ErrorCode.PARAM_INVALID, "里程碑临近天数不能为空");
        }
        if (rawNearDays < SettingDefaults.MIN_NEAR_DAYS || rawNearDays > SettingDefaults.MAX_NEAR_DAYS) {
            throw new BizException(ErrorCode.PARAM_INVALID, "里程碑临近天数需在 1 ~ 30 之间");
        }
        return rawNearDays;
    }
}
