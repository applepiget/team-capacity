package com.team.capacity.auth.context;

import com.team.capacity.auth.enums.DataScopeEnum;
import com.team.capacity.auth.vo.RoleBriefVO;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 当前请求的登录身份：由 AuthInterceptor 每次请求按库构建（账号 + 启用角色 + 权限点并集 + 数据范围）。
 */
@Data
@NoArgsConstructor
public class AuthUser implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 账号 ID */
    private String userId;

    /** 登录账号 */
    private String username;

    /** 绑定的人员 ID（可空） */
    private String personId;

    /** 绑定人员姓名（可空） */
    private String personName;

    /** 是否需强制改密 */
    private boolean mustChangePwd;

    /** 启用角色列表 */
    private List<RoleBriefVO> roles = new ArrayList<>();

    /** 权限点并集（manager 为全部可配置权限点） */
    private Set<String> permissions = new LinkedHashSet<>();

    /** 数据范围：多个角色取最宽 */
    private DataScopeEnum dataScope = DataScopeEnum.OWN;

    /**
     * 是否拥有某权限点。
     *
     * @param code 权限点编码
     * @return true 表示拥有
     */
    public boolean hasPermission(String code) {
        return code != null && permissions != null && permissions.contains(code);
    }

    /**
     * 是否拥有给定权限点之一。
     *
     * @param codes 权限点编码数组
     * @return true 表示至少拥有一个
     */
    public boolean hasAnyPermission(String... codes) {
        if (codes == null) {
            return false;
        }
        for (String code : codes) {
            if (hasPermission(code)) {
                return true;
            }
        }
        return false;
    }

    /**
     * 是否拥有某角色（按启用角色编码）。
     *
     * @param roleCode 角色编码
     * @return true 表示拥有
     */
    public boolean hasRole(String roleCode) {
        if (roleCode == null || roles == null) {
            return false;
        }
        for (RoleBriefVO role : roles) {
            if (roleCode.equals(role.getRoleCode())) {
                return true;
            }
        }
        return false;
    }

    /**
     * 数据范围是否为全部数据。
     *
     * @return true 表示全部数据
     */
    public boolean hasDataScopeAll() {
        return DataScopeEnum.ALL == dataScope;
    }

    /**
     * 绑定人员是否为目标人员。
     *
     * @param targetPersonId 目标人员 ID
     * @return true 表示同一人
     */
    public boolean isSelf(String targetPersonId) {
        return personId != null && personId.equals(targetPersonId);
    }
}
