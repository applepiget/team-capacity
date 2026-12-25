package com.team.capacity.capacity.vo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.math.BigDecimal;
import java.util.List;

/**
 * 人员负载视图（API-15）：<b>覆盖全部计产能人员</b>，按占比降序。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class PersonLoadVO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 区间开始 */
    private String startDate;

    /** 区间结束 */
    private String endDate;

    /** 区间工作日数 */
    private Integer workdayCount;

    /** 本次核算的系数（页面脚注用） */
    private BigDecimal saturationFactor;

    /** 计产能人数 = items 长度，与 API-13 的 capacityPersonCount 同源 */
    private Integer personCount;

    /** 负载行，按占比降序、同占比按姓名升序 */
    private List<PersonLoadItemVO> items;

    /** 超载人数（gap > 0） */
    private Integer overloadedCount;

    /** 完全没排活的人数（workload = 0） */
    private Integer idleCount;
}
