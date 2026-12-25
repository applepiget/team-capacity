package com.team.capacity.config.domain;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 配置快照：不可变值对象，供 M-02 / M-03 消费。
 *
 * <p>为什么不在下游直接读 {@code SettingEntity}：实体带 setter，任何调用方都能顺手改一行，
 * 而「改了配置对象」这种副作用不会报错、只会让同一次核算的后续步骤用上不一致的系数。
 * 快照只出不进，下游拿到的数在同一轮计算里一定是同一个值。</p>
 *
 * <p>另：本对象<b>不缓存</b>。每次核算重新取一次（单行主键查询，成本可忽略），
 * 因为参数变更必须即时生效（方案 R-12）—— 缓存一旦存在，就要回答「什么时候失效」，
 * 而这个问题的答案只能是「有人忘了刷」。</p>
 */
public final class SettingSnapshot {

    private final BigDecimal saturationFactor;

    private final int onlineExcluded;

    private final int nearDays;

    private final LocalDateTime updatedAt;

    private final String updatedBy;

    /**
     * 构造快照。
     *
     * @param saturationFactor 饱和度系数
     * @param onlineExcluded   已投产是否移出已排期：1 移出 / 0 保留
     * @param nearDays         里程碑临近天数
     * @param updatedAt        最后修改时间，可能为 null
     * @param updatedBy        最后修改人，可能为 null
     */
    public SettingSnapshot(BigDecimal saturationFactor,
                           int onlineExcluded,
                           int nearDays,
                           LocalDateTime updatedAt,
                           String updatedBy) {
        this.saturationFactor = saturationFactor;
        this.onlineExcluded = onlineExcluded;
        this.nearDays = nearDays;
        this.updatedAt = updatedAt;
        this.updatedBy = updatedBy;
    }

    public BigDecimal getSaturationFactor() {
        return saturationFactor;
    }

    public int getOnlineExcluded() {
        return onlineExcluded;
    }

    public int getNearDays() {
        return nearDays;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    public String getUpdatedBy() {
        return updatedBy;
    }

    /**
     * 已投产任务是否计入已排期工作量。
     *
     * <p>把「1 移出」这个容易读反的码值收成一个语义化判断，下游不必再写
     * {@code if (onlineExcluded == 1)} —— 那行代码在别处被抄错方向时没有任何提示。</p>
     *
     * @return true 表示已投产任务仍计入已排期（即开关关闭了移出）
     */
    public boolean isOnlineTaskCounted() {
        return onlineExcluded != 1;
    }

    @Override
    public String toString() {
        return "SettingSnapshot{saturationFactor=" + saturationFactor
                + ", onlineExcluded=" + onlineExcluded
                + ", nearDays=" + nearDays
                + ", updatedAt=" + updatedAt
                + ", updatedBy=" + updatedBy + '}';
    }
}
