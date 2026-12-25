package com.team.capacity.person.vo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

/**
 * 人员统计：三条口径唯一出口，M-03 只消费不重算。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class PersonStatsVO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 在岗自有人员数 */
    private Integer activeOwnCount;

    /** 在岗外援人员数 */
    private Integer activeOutsourceCount;

    /** 参与产能计算人数：在岗且计产能开启（自有 + 外援） */
    private Integer capacityCount;
}
