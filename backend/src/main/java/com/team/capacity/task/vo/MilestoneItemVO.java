package com.team.capacity.task.vo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.time.LocalDate;

/**
 * 里程碑临近列表的一行：一个任务一条，只带最近的那个节点。
 *
 * <p>为什么一行只带一个节点而不是三个日期：这是「催办清单」，
 * 负责人关心的是「下一件事什么时候到期」，不是「三个节点分别在哪天」。
 * 三个日期在任务详情页能看全，这里重复展示只会让一屏能看的信息量减半。</p>
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class MilestoneItemVO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 任务 ID */
    private String taskId;

    /** 任务编号，列表首列，方便口头对号 */
    private String taskNo;

    /** 任务名称 */
    private String taskName;

    /** 最近节点的里程碑类型：1 功能测试版 / 2 正式版 / 3 投产 */
    private Integer milestoneType;

    /** 里程碑类型文案 */
    private String milestoneTypeDesc;

    /** 该节点日期 */
    private LocalDate milestoneDate;

    /** 距今天数：0 = 今天到期，1 = 明天到期 */
    private Integer daysLeft;

    /** 任务状态码 */
    private Integer status;

    /** 任务状态文案 */
    private String statusDesc;

    /** 当天边界提示：与任务列表同一口径（今天开始 / 今天提测 / 今天交付 / 今天投产），非当天为 null */
    private String statusHint;
}
