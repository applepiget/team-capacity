package com.team.capacity.auth.constant;

/**
 * 权限点编码常量：供注解、枚举与业务判断引用（编译期常量，可直接写入注解）。
 *
 * <p>权限点固定为代码枚举（{@code PermissionEnum}），不做数据库配置化；
 * 角色与权限点的关系存 {@code team_role_permission}。</p>
 */
public final class PermissionCodes {

    /** 任务：查看列表与详情 */
    public static final String TASK_VIEW = "task:view";

    /** 任务：新建 */
    public static final String TASK_CREATE = "task:create";

    /** 任务：编辑 / 批量编辑 */
    public static final String TASK_UPDATE = "task:update";

    /** 任务：删除 / 批量删除 */
    public static final String TASK_DELETE = "task:delete";

    /** 任务：状态流转 */
    public static final String TASK_STATUS = "task:status";

    /** 任务：调整工作量 */
    public static final String TASK_WORKLOAD = "task:workload";

    /** 里程碑提醒 */
    public static final String MILESTONE_VIEW = "milestone:view";

    /** 版本交付 */
    public static final String DELIVERY_VIEW = "delivery:view";

    /** 产能总览 */
    public static final String CAPACITY_VIEW = "capacity:view";

    /** 人员负载 */
    public static final String CAPACITY_LOAD_VIEW = "capacity:load:view";

    /** 月度趋势 */
    public static final String CAPACITY_TREND_VIEW = "capacity:trend:view";

    /** 人员：查看列表 / 统计 */
    public static final String PERSON_VIEW = "person:view";

    /** 人员：新增 / 编辑 / 删除 */
    public static final String PERSON_MANAGE = "person:manage";

    /** 数据交换：任务导入（含模板下载） */
    public static final String EXCHANGE_IMPORT = "exchange:import";

    /** 数据交换：任务导出 */
    public static final String EXCHANGE_EXPORT = "exchange:export";

    /** 数据交换：全量备份 */
    public static final String EXCHANGE_BACKUP = "exchange:backup";

    /** 系统配置 */
    public static final String CONFIG_MANAGE = "config:manage";

    /** 账号管理 */
    public static final String ACCOUNT_MANAGE = "account:manage";

    /** 角色权限管理 */
    public static final String ROLE_MANAGE = "role:manage";

    /** 条线：记录中心查看（主观评价 + 加减分） */
    public static final String LINE_RECORD_VIEW = "line:record:view";

    /** 条线：提交主观评价 */
    public static final String LINE_EVALUATE = "line:evaluate";

    /** 条线：加减分 / 撤销 / 证明上传 */
    public static final String LINE_SCORE = "line:score";

    /** 条线：条线设置（维度维护与年度规则） */
    public static final String LINE_MANAGE = "line:manage";

    /** 虚拟权限点：登录即可（不参与角色配置） */
    public static final String LOGIN = "auth:login";

    private PermissionCodes() {
    }
}
