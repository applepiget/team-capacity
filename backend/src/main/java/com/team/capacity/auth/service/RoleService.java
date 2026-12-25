package com.team.capacity.auth.service;

import com.team.capacity.auth.dto.RoleSaveDTO;
import com.team.capacity.auth.dto.RoleStatusDTO;
import com.team.capacity.auth.vo.PermissionGroupVO;
import com.team.capacity.auth.vo.RoleDetailVO;
import com.team.capacity.auth.vo.RoleOptionVO;
import com.team.capacity.auth.vo.RoleVO;

import java.util.List;

/**
 * 角色与权限配置服务（管理操作需 role:manage）。
 */
public interface RoleService {

    /**
     * 角色列表（含绑定账号数、权限点数）。
     *
     * @return 角色列表
     */
    List<RoleVO> list();

    /**
     * 角色详情 + 已勾选权限点（manager 返回全部可配置权限点）。
     *
     * @param roleId 角色 ID
     * @return 角色详情
     */
    RoleDetailVO detail(String roleId);

    /**
     * 权限点分组树（不含虚拟权限点 auth:login）。
     *
     * @return 分组列表
     */
    List<PermissionGroupVO> permissionTree();

    /**
     * 启用角色精简列表，供账号管理页角色多选下拉（登录即可调用）。
     *
     * @return 角色选项
     */
    List<RoleOptionVO> options();

    /**
     * 新建自定义角色（isSystem=0、启用）。
     *
     * @param dto 角色信息与权限点
     * @return 新建后的角色详情
     */
    RoleDetailVO create(RoleSaveDTO dto);

    /**
     * 更新角色基本信息、数据范围与权限点（manager 拒绝；权限全量重建）。
     *
     * @param dto 角色信息与权限点
     */
    void update(RoleSaveDTO dto);

    /**
     * 启用 / 停用自定义角色（内置角色拒绝；有账号绑定拒绝停用）。
     *
     * @param dto 角色 ID 与状态
     */
    void setStatus(RoleStatusDTO dto);

    /**
     * 删除自定义角色（内置角色拒绝；有账号绑定拒绝）。
     *
     * @param roleId 角色 ID
     */
    void delete(String roleId);
}
