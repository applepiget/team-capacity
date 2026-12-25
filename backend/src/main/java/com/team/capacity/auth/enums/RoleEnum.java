package com.team.capacity.auth.enums;

/**
 * 内置角色编码（固定 4 个：系统管理员 / 团队负责人 / 团队成员 / 只读用户）。
 *
 * <p>角色与权限已改为「库中角色 + 权限点」配置化（见 {@code team_role} / {@code team_role_permission}），
 * 本枚举只用于：内置角色种子常量、{@code manager} 全权判定、M-08 的 {@code team_leader} 身份判定。
 * 接口鉴权一律使用 {@code @RequirePermission}，不再按角色枚举判断。</p>
 */
public enum RoleEnum {

    /** 系统管理员：内置全权角色（权限固定全部，不可修改） */
    MANAGER("manager", "系统管理员"),

    /** 团队负责人：内置全权角色（初始全部权限，可在角色权限页调整） */
    TEAM_LEADER("team_leader", "团队负责人"),

    /** 团队成员：查看全团队，任务操作限本人负责或参与 */
    MEMBER("member", "团队成员"),

    /** 只读用户：全站只读 */
    VIEWER("viewer", "只读用户");

    private final String code;

    private final String desc;

    RoleEnum(String code, String desc) {
        this.code = code;
        this.desc = desc;
    }

    public String getCode() {
        return code;
    }

    public String getDesc() {
        return desc;
    }

    /**
     * 按编码找内置角色，找不到返回 null（自定义角色）。
     *
     * @param code 角色编码
     * @return 内置角色枚举或 null
     */
    public static RoleEnum fromCodeOrNull(String code) {
        for (RoleEnum role : values()) {
            if (role.code.equals(code)) {
                return role;
            }
        }
        return null;
    }

    /**
     * 是否为内置角色编码。
     *
     * @param code 角色编码
     * @return true 表示内置角色
     */
    public static boolean isBuiltin(String code) {
        return fromCodeOrNull(code) != null;
    }
}
