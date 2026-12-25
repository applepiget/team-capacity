package com.team.capacity.auth.enums;

import com.team.capacity.auth.constant.PermissionCodes;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 权限点枚举（23 个可配置 + 1 个虚拟「登录即可」）。
 *
 * <p>权限点固定为代码枚举，不做数据库配置化；分组与名称用于前端「角色权限」页的权限树展示。
 * {@link #LOGIN} 不参与角色配置、不出现在权限树与 /auth/me 的 permissions 中。</p>
 */
public enum PermissionEnum {

    /** 虚拟权限点：登录即可调用（不走角色配置） */
    LOGIN(PermissionCodes.LOGIN, "登录即可", "auth", "认证", "登录即可调用，不参与角色配置", 0, false),

    TASK_VIEW(PermissionCodes.TASK_VIEW, "查看任务", "task", "任务管理", "任务列表与详情查看", 11, true),
    TASK_CREATE(PermissionCodes.TASK_CREATE, "新建任务", "task", "任务管理", "新建任务", 12, true),
    TASK_UPDATE(PermissionCodes.TASK_UPDATE, "编辑任务", "task", "任务管理", "编辑任务、批量编辑；仅本人相关范围时限本人负责的任务", 13, true),
    TASK_DELETE(PermissionCodes.TASK_DELETE, "删除任务", "task", "任务管理", "删除任务、批量删除", 14, true),
    TASK_STATUS(PermissionCodes.TASK_STATUS, "任务状态流转", "task", "任务管理", "暂停 / 恢复 / 人工状态变更；仅本人相关范围时限本人参与的任务", 15, true),
    TASK_WORKLOAD(PermissionCodes.TASK_WORKLOAD, "调整工作量", "task", "任务管理", "按需求项调整总工作量；仅本人相关范围时限本人参与的任务", 16, true),

    MILESTONE_VIEW(PermissionCodes.MILESTONE_VIEW, "里程碑提醒", "delivery", "版本与里程碑", "里程碑提醒列表", 21, true),
    DELIVERY_VIEW(PermissionCodes.DELIVERY_VIEW, "版本交付", "delivery", "版本与里程碑", "版本交付统计与月度明细", 22, true),

    CAPACITY_VIEW(PermissionCodes.CAPACITY_VIEW, "产能总览", "capacity", "产能管理", "产能总览与明细", 31, true),
    CAPACITY_LOAD_VIEW(PermissionCodes.CAPACITY_LOAD_VIEW, "人员负载", "capacity", "产能管理", "人员负载明细", 32, true),
    CAPACITY_TREND_VIEW(PermissionCodes.CAPACITY_TREND_VIEW, "月度趋势", "capacity", "产能管理", "月度产能趋势", 33, true),

    PERSON_VIEW(PermissionCodes.PERSON_VIEW, "查看人员", "person", "人员管理", "人员列表与统计", 41, true),
    PERSON_MANAGE(PermissionCodes.PERSON_MANAGE, "人员维护", "person", "人员管理", "人员新增 / 编辑 / 删除 / 批量操作", 42, true),

    EXCHANGE_IMPORT(PermissionCodes.EXCHANGE_IMPORT, "任务导入", "exchange", "数据交换", "下载导入模板、导入任务", 51, true),
    EXCHANGE_EXPORT(PermissionCodes.EXCHANGE_EXPORT, "任务导出", "exchange", "数据交换", "导出任务 Excel", 52, true),
    EXCHANGE_BACKUP(PermissionCodes.EXCHANGE_BACKUP, "全量备份", "exchange", "数据交换", "导出全量备份文件", 53, true),

    CONFIG_MANAGE(PermissionCodes.CONFIG_MANAGE, "系统配置", "system", "系统管理", "饱和度系数与工作日历保存", 61, true),
    ACCOUNT_MANAGE(PermissionCodes.ACCOUNT_MANAGE, "账号管理", "system", "系统管理", "账号列表、新建、改角色、重置密码、启停用", 62, true),
    ROLE_MANAGE(PermissionCodes.ROLE_MANAGE, "角色权限管理", "system", "系统管理", "角色与权限点配置、新建/编辑/停用/删除自定义角色", 63, true),

    LINE_RECORD_VIEW(PermissionCodes.LINE_RECORD_VIEW, "条线记录中心", "line", "条线管理", "记录中心查看主观评价与加减分记录（按角色与数据范围裁剪）", 71, true),
    LINE_EVALUATE(PermissionCodes.LINE_EVALUATE, "提交主观评价", "line", "条线管理", "团队负责人对参评成员提交主观评价（仅当前年度）", 72, true),
    LINE_SCORE(PermissionCodes.LINE_SCORE, "条线加减分 / 撤销", "line", "条线管理", "条线负责人在本人维度加减分、撤销当前年度有效记录与上传证明图片", 73, true),
    LINE_MANAGE(PermissionCodes.LINE_MANAGE, "条线设置", "line", "条线管理", "维度新增/编辑/逻辑删除、分配负责人与年度评分排名规则保存", 74, true);

    private final String permCode;

    private final String permName;

    private final String groupCode;

    private final String groupName;

    private final String description;

    private final int sortNo;

    private final boolean configurable;

    PermissionEnum(String permCode, String permName, String groupCode, String groupName,
                   String description, int sortNo, boolean configurable) {
        this.permCode = permCode;
        this.permName = permName;
        this.groupCode = groupCode;
        this.groupName = groupName;
        this.description = description;
        this.sortNo = sortNo;
        this.configurable = configurable;
    }

    public String getPermCode() {
        return permCode;
    }

    public String getPermName() {
        return permName;
    }

    public String getGroupCode() {
        return groupCode;
    }

    public String getGroupName() {
        return groupName;
    }

    public String getDescription() {
        return description;
    }

    public int getSortNo() {
        return sortNo;
    }

    public boolean isConfigurable() {
        return configurable;
    }

    /**
     * 全部可配置权限点，按 sortNo 升序。
     *
     * @return 不可变列表
     */
    public static List<PermissionEnum> configurableList() {
        List<PermissionEnum> list = new ArrayList<>();
        for (PermissionEnum item : values()) {
            if (item.configurable) {
                list.add(item);
            }
        }
        list.sort(Comparator.comparingInt(PermissionEnum::getSortNo));
        return Collections.unmodifiableList(list);
    }

    /**
     * 全部可配置权限点编码（有序集合），供 manager 全权展开与配置页使用。
     *
     * @return 有序不可变集合
     */
    public static Set<String> configurableCodes() {
        Set<String> codes = new LinkedHashSet<>();
        for (PermissionEnum item : configurableList()) {
            codes.add(item.permCode);
        }
        return Collections.unmodifiableSet(codes);
    }

    /**
     * 是否为可配置权限点编码。
     *
     * @param code 权限点编码
     * @return true 表示可配置（排除 auth:login 与未知编码）
     */
    public static boolean isConfigurable(String code) {
        if (code == null) {
            return false;
        }
        for (PermissionEnum item : values()) {
            if (item.configurable && item.permCode.equals(code)) {
                return true;
            }
        }
        return false;
    }
}
