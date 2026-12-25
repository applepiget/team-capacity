package com.team.capacity.auth.service;

import java.util.List;
import java.util.Set;

/**
 * 账号角色与权限查询服务：对 M-08 等业务模块发布（只读，不直接读 auth 表）。
 */
public interface AccountRoleQueryService {

    /**
     * 人员是否拥有某启用角色（启用账号 + 启用角色）。
     *
     * @param personId 人员 ID
     * @param roleCode 角色编码
     * @return true 表示拥有
     */
    boolean hasRole(String personId, String roleCode);

    /**
     * 人员是否为团队负责人（hasRole(personId, "team_leader") 的便捷方法）。
     *
     * @param personId 人员 ID
     * @return true 表示团队负责人
     */
    boolean isTeamLeader(String personId);

    /**
     * 人员是否拥有某权限点（按启用角色权限并集；manager 视为全部）。
     *
     * @param personId       人员 ID
     * @param permissionCode 权限点编码
     * @return true 表示拥有
     */
    boolean hasPermission(String personId, String permissionCode);

    /**
     * 某角色下全部启用账号绑定的在岗人员 ID。
     *
     * @param roleCode 角色编码
     * @return 人员 ID 列表；无则空集合
     */
    List<String> listPersonIdsByRole(String roleCode);

    /**
     * 人员当前启用角色编码集合。
     *
     * @param personId 人员 ID
     * @return 角色编码集合；无账号或停用返回空集
     */
    Set<String> roleCodesOfPerson(String personId);
}
