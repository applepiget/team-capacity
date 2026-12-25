package com.team.capacity.task.domain;

import com.team.capacity.task.enums.TaskStatusEnum;

import java.time.LocalDate;
import java.time.ZoneId;

/**
 * 任务状态日期判定：{@code 10~50} 由日期唯一推导，是自动状态的唯一规则实现。
 *
 * <p>规则：按「投产 → 交付正式版 → 功能测试 → 计划开始」从高到低，命中第一个
 * {@code 里程碑日期 < 今天}（已过完）的阶段；里程碑当天仍保持上一阶段，
 * 由 {@link #hintOf} 返回「今天开始 / 今天提测 / 今天交付 / 今天投产」提示，
 * 次日零点刷新后进入下一阶段；都未过完为待开始。
 * 缺哪个日期跳过哪个节点，同日多个里程碑取最高阶段。</p>
 *
 * <p>缺计划开始日期（导入任务模板不含该列）：以测试版本时间为界，未到提测前视为
 * 已进入开发阶段（不落「待开始」）；若连测试版本时间也缺失，则按原规则落「待开始」。</p>
 */
public final class TaskStatusResolver {

    /** 业务时区：固定东八区，不依赖部署环境默认时区 */
    public static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Shanghai");

    /** 里程碑当天提示文案 */
    public static final String HINT_START = "今天开始";

    public static final String HINT_FT = "今天提测";

    public static final String HINT_RELEASE = "今天交付";

    public static final String HINT_PROD = "今天投产";

    private TaskStatusResolver() {
    }

    /**
     * 当前业务日期（东八区）。
     *
     * @return 今天
     */
    public static LocalDate today() {
        return LocalDate.now(BUSINESS_ZONE);
    }

    /**
     * 是否为人工干预状态（刷新时不覆盖）。
     *
     * @param status 状态码
     * @return true 表示已关闭 / 已暂停 / 已取消
     */
    public static boolean isManual(Integer status) {
        return TaskStatusEnum.CLOSED.getCode().equals(status)
                || TaskStatusEnum.PAUSED.getCode().equals(status)
                || TaskStatusEnum.CANCELLED.getCode().equals(status);
    }

    /**
     * 按日期计算任务状态。
     *
     * @param today         业务日期
     * @param planStartDate 计划开始日期，可空
     * @param ftDate        功能测试日期，可空
     * @param releaseDate   交付正式版日期，可空
     * @param prodDate      投产日期，可空
     * @return 状态码（10~50）
     */
    public static Integer resolve(LocalDate today, LocalDate planStartDate, LocalDate ftDate,
                                  LocalDate releaseDate, LocalDate prodDate) {
        if (passed(today, prodDate)) {
            return TaskStatusEnum.LIVE.getCode();
        }
        if (passed(today, releaseDate)) {
            return TaskStatusEnum.DELIVERED.getCode();
        }
        if (passed(today, ftDate)) {
            return TaskStatusEnum.TESTING.getCode();
        }
        boolean developing;
        if (planStartDate != null) {
            developing = passed(today, planStartDate);
        } else {
            // 缺计划开始日期（导入任务）：测试版本时间未到即视为已进入开发；两者都没有则仍待开始
            developing = ftDate != null;
        }
        if (developing) {
            return TaskStatusEnum.DEVELOPING.getCode();
        }
        return TaskStatusEnum.PENDING.getCode();
    }

    /**
     * 当天边界提示：今天恰为某里程碑日期时返回提示文案，同日多个取最高阶段。
     *
     * @param today         业务日期
     * @param planStartDate 计划开始日期，可空
     * @param ftDate        功能测试日期，可空
     * @param releaseDate   交付正式版日期，可空
     * @param prodDate      投产日期，可空
     * @param status        当前状态码；人工干预状态不提示
     * @return 提示文案，非当天返回 null
     */
    public static String hintOf(LocalDate today, LocalDate planStartDate, LocalDate ftDate,
                                LocalDate releaseDate, LocalDate prodDate, Integer status) {
        if (today == null || isManual(status)) {
            return null;
        }
        if (today.equals(prodDate)) {
            return HINT_PROD;
        }
        if (today.equals(releaseDate)) {
            return HINT_RELEASE;
        }
        if (today.equals(ftDate)) {
            return HINT_FT;
        }
        if (today.equals(planStartDate)) {
            return HINT_START;
        }
        return null;
    }

    /**
     * 里程碑是否已过完：日期非空且严格早于今天。
     *
     * <p>里程碑当天不算进入下一阶段（当天显示「今天投产」等提示，仍保持上一阶段），
     * 次日零点刷新后状态才推进。</p>
     *
     * @param today     业务日期
     * @param milestone 里程碑日期
     * @return true 表示已过完
     */
    private static boolean passed(LocalDate today, LocalDate milestone) {
        return milestone != null && today.isAfter(milestone);
    }
}
