package com.team.capacity.config.vo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.math.BigDecimal;

/**
 * 配置视图：读接口与保存接口<b>共用同一结构</b>。
 *
 * <p>保存后直接把返回值填回表单，不再二次 {@code get} ——
 * 少一次往返，也少一次「保存成功但显示旧值」的机会。</p>
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class SettingVO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 饱和度系数，两位小数（1.20 不写成 1.2，避免误以为精度变了） */
    private BigDecimal saturationFactor;

    /** 已投产是否移出已排期：1 移出 / 0 保留 */
    private Integer onlineExcluded;

    /** 里程碑临近天数 */
    private Integer nearDays;

    /** 最后修改时间，yyyy-MM-dd HH:mm:ss；无记录时为 null */
    private String updatedAt;

    /** 最后修改人；无记录时为 null */
    private String updatedBy;
}
