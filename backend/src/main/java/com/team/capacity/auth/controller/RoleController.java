package com.team.capacity.auth.controller;

import com.team.capacity.auth.annotation.RequirePermission;
import com.team.capacity.auth.constant.PermissionCodes;
import com.team.capacity.auth.dto.RoleIdDTO;
import com.team.capacity.auth.dto.RoleSaveDTO;
import com.team.capacity.auth.dto.RoleStatusDTO;
import com.team.capacity.auth.service.RoleService;
import com.team.capacity.auth.vo.PermissionGroupVO;
import com.team.capacity.auth.vo.RoleDetailVO;
import com.team.capacity.auth.vo.RoleOptionVO;
import com.team.capacity.auth.vo.RoleVO;
import com.team.capacity.common.api.Result;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.validation.Valid;
import java.util.List;

/**
 * 角色权限管理：角色列表、权限树、新建 / 更新 / 启停 / 删除；options 登录即可（供账号页角色下拉）。
 */
@RestController
@RequestMapping("/udp-aplt/team/role")
public class RoleController {

    private final RoleService roleService;

    public RoleController(RoleService roleService) {
        this.roleService = roleService;
    }

    /**
     * 角色列表（含绑定账号数、权限点数）。
     *
     * @return 角色列表
     */
    @RequirePermission(PermissionCodes.ROLE_MANAGE)
    @PostMapping("/list")
    public Result<List<RoleVO>> list() {
        return Result.ok(roleService.list());
    }

    /**
     * 角色详情 + 已勾选权限点。
     *
     * @param dto 角色 ID
     * @return 角色详情
     */
    @RequirePermission(PermissionCodes.ROLE_MANAGE)
    @PostMapping("/detail")
    public Result<RoleDetailVO> detail(@Valid @RequestBody RoleIdDTO dto) {
        return Result.ok(roleService.detail(dto.getRoleId()));
    }

    /**
     * 权限点分组树。
     *
     * @return 分组列表
     */
    @RequirePermission(PermissionCodes.ROLE_MANAGE)
    @PostMapping("/permissionTree")
    public Result<List<PermissionGroupVO>> permissionTree() {
        return Result.ok(roleService.permissionTree());
    }

    /**
     * 新建自定义角色。
     *
     * @param dto 角色信息与权限点
     * @return 新建后的角色详情
     */
    @RequirePermission(PermissionCodes.ROLE_MANAGE)
    @PostMapping("/create")
    public Result<RoleDetailVO> create(@Valid @RequestBody RoleSaveDTO dto) {
        return Result.ok(roleService.create(dto));
    }

    /**
     * 更新角色基本信息与权限点。
     *
     * @param dto 角色信息与权限点
     * @return 空
     */
    @RequirePermission(PermissionCodes.ROLE_MANAGE)
    @PostMapping("/update")
    public Result<Void> update(@Valid @RequestBody RoleSaveDTO dto) {
        roleService.update(dto);
        return Result.ok();
    }

    /**
     * 启用 / 停用自定义角色。
     *
     * @param dto 角色 ID 与状态
     * @return 空
     */
    @RequirePermission(PermissionCodes.ROLE_MANAGE)
    @PostMapping("/setStatus")
    public Result<Void> setStatus(@Valid @RequestBody RoleStatusDTO dto) {
        roleService.setStatus(dto);
        return Result.ok();
    }

    /**
     * 删除自定义角色。
     *
     * @param dto 角色 ID
     * @return 空
     */
    @RequirePermission(PermissionCodes.ROLE_MANAGE)
    @PostMapping("/delete")
    public Result<Void> delete(@Valid @RequestBody RoleIdDTO dto) {
        roleService.delete(dto.getRoleId());
        return Result.ok();
    }

    /**
     * 启用角色精简列表（登录即可，供账号管理页角色多选）。
     *
     * @return 角色选项
     */
    @RequirePermission(PermissionCodes.LOGIN)
    @PostMapping("/options")
    public Result<List<RoleOptionVO>> options() {
        return Result.ok(roleService.options());
    }
}
