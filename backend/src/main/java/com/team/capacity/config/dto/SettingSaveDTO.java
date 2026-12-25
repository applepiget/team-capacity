package com.team.capacity.config.dto;

import lombok.Data;

import javax.validation.constraints.NotNull;
import java.io.Serializable;
import java.math.BigDecimal;

/**
 * 保存配置入参：三个字段<b>全部必填</b>。
 *
 * <p>整体覆盖语义，不做部分更新 —— 前端保存时也在提交同一份表单的三个值，
 * 缺一个就说明调用方理解错了契约，此时报 1001 比「悄悄保留旧值」安全。</p>
 *
 * <p>范围校验（0.50~3.00、小数位 ≤2、1~30）不放在注解里，放在 Service：
 * 注解的默认提示是英文且难带区间，Service 里能给出「系数需在 0.50 ~ 3.00 之间」这类中文提示。</p>
 */
@Data
public class SettingSaveDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 饱和度系数，0.50~3.00，最多两位小数 */
    @NotNull(message = "饱和度系数不能为空")
    private BigDecimal saturationFactor;

    /** 已投产是否移出已排期：1 移出 / 0 保留 */
    @NotNull(message = "已投产任务是否移出已排期不能为空")
    private Integer onlineExcluded;

    /** 里程碑临近天数，1~30 */
    @NotNull(message = "里程碑临近天数不能为空")
    private Integer nearDays;
}
