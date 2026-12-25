package com.team.capacity.config.converter;

import com.team.capacity.config.domain.SettingSnapshot;
import com.team.capacity.config.entity.SettingEntity;
import com.team.capacity.config.vo.SettingVO;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * 配置实体 / 快照 / 视图之间的转换：时间格式在此单点生成，前端不重算。
 */
public final class SettingConverter {

    /** 接口时间格式，全项目统一 */
    private static final DateTimeFormatter DATE_TIME_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private SettingConverter() {
    }

    /**
     * 实体转不可变快照。
     *
     * @param entity 配置实体，不能为 null
     * @return 快照
     */
    public static SettingSnapshot toSnapshot(SettingEntity entity) {
        return new SettingSnapshot(
                entity.getSaturationFactor(),
                entity.getOnlineExcluded() == null ? 1 : entity.getOnlineExcluded(),
                entity.getNearDays() == null ? 7 : entity.getNearDays(),
                entity.getUpdatedAt(),
                entity.getUpdatedBy());
    }

    /**
     * 快照转视图。
     *
     * @param snapshot 快照，不能为 null
     * @return 视图
     */
    public static SettingVO toVO(SettingSnapshot snapshot) {
        return new SettingVO(
                snapshot.getSaturationFactor(),
                snapshot.getOnlineExcluded(),
                snapshot.getNearDays(),
                formatTime(snapshot.getUpdatedAt()),
                snapshot.getUpdatedBy());
    }

    /**
     * 时间格式化，null 原样返回 null。
     *
     * @param time 时间
     * @return yyyy-MM-dd HH:mm:ss
     */
    public static String formatTime(LocalDateTime time) {
        return time == null ? null : DATE_TIME_FORMATTER.format(time);
    }
}
