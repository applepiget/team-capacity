package com.team.capacity.common.exception;

/**
 * 业务错误码字典。仅使用有明确含义的码，不新造无语义码。
 */
public enum ErrorCode {

    /** 入参不合法（必填、格式、枚举、分页边界） */
    PARAM_INVALID(1001, "参数不合法"),

    /** 当前角色无权调用该接口 */
    NO_PERMISSION(1003, "当前角色无权限"),

    /** 唯一业务键冲突 */
    DUPLICATE(1004, "业务对象重复"),

    /** 目标对象不存在 */
    NOT_FOUND(1005, "业务对象不存在"),

    /** 目标对象存在关联数据，不可删除 */
    REFERENCED(1006, "业务对象存在关联数据，不可删除"),

    /** 缺少令牌、验签失败或 claims 缺失 */
    UNAUTHORIZED(1009, "登录态失效，请重新登录"),

    /** 登录失败：账号或密码错误、账号锁定/停用、绑定人员不可用、未分配可用角色 */
    LOGIN_FAILED(1010, "账号或密码错误"),

    /** 任务状态迁移非法，或工作量、日期等取值非法 */
    STATUS_INVALID(2001, "任务状态或取值不合法"),

    /** 任务参与人配置非法：为空、负责人不是恰好一个、新增离场人员 */
    MEMBER_INVALID(2002, "参与人配置不合法"),

    /** 统计区间的开始晚于结束，或区间跨越不允许的范围 */
    RANGE_INVALID(2003, "统计区间不合法"),

    /** 导入文件行级校验失败：附 data.failed 明细，整批未写入 */
    IMPORT_INVALID(2004, "导入文件校验失败"),

    /** 日历日期或类型不合法：日期不存在、不在请求年月内、同批重复、类型越界 */
    CALENDAR_INVALID(2005, "日历日期或类型不合法"),

    /** 乐观锁版本不匹配，数据已被他人修改 */
    VERSION_CONFLICT(2006, "数据已被他人修改，请刷新"),

    /** 导入文件不可用（文件级）：非 xlsx、空文件、缺必填列、超行数/大小、解析异常 */
    FILE_INVALID(2007, "导入文件不可用"),

    /** 未预期的系统异常 */
    SYSTEM_ERROR(5001, "系统内部错误");

    private final int code;

    private final String msg;

    ErrorCode(int code, String msg) {
        this.code = code;
        this.msg = msg;
    }

    public int getCode() {
        return code;
    }

    public String getMsg() {
        return msg;
    }
}
