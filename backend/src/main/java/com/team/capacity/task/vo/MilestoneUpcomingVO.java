package com.team.capacity.task.vo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.util.List;

/**
 * 里程碑临近视图。
 *
 * <p>{@code days} 是<b>实际生效</b>的窗口天数（请求未传时由配置补齐），回显给前端是为了
 * 让页面标题「未来 N 天」与列表口径必然一致 —— 前端若自己写死 7，
 * 系统管理员把配置改成 14 之后，标题与列表就会各说各话。</p>
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class MilestoneUpcomingVO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 实际生效的临近天数（含今天，窗口为 [今天, 今天+days]） */
    private Integer days;

    /** 列表，按 daysLeft 升序、milestoneType 升序、taskId 升序 */
    private List<MilestoneItemVO> list;
}
