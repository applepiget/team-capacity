package com.team.capacity.person.vo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

/**
 * 计产能人员精简视图：供 M-03 产能核算取「计产能人数 + 姓名 + 类型」。
 *
 * <p>为什么不复用 {@code PersonVO}：产能核算只需要展示负载表用的四列，
 * 多给状态/备注/更新时间只会让调用方误以为这些字段参与了口径。</p>
 *
 * <p>为什么不复用 {@code countCapacityPersons()} 只取个数字：产能公式里的 {@code P}
 * 与负载表的行数必须来自<b>同一次查询的快照</b>。分两次取，并发下会出现
 * 「P=5 但负载表只有 4 行」的自相矛盾，且只在窗口期出现、极难复现。</p>
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class CapacityPersonVO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 人员 ID */
    private String personId;

    /** 姓名 */
    private String personName;

    /** 类型码：1 自有 / 2 外援 */
    private Integer personType;

    /** 类型文案 */
    private String personTypeDesc;
}
