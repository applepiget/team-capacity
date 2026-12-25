package com.team.capacity.auth.controller;

import com.team.capacity.auth.annotation.RequirePermission;
import com.team.capacity.auth.constant.PermissionCodes;
import com.team.capacity.auth.dto.UserBindPersonDTO;
import com.team.capacity.auth.dto.UserCreateDTO;
import com.team.capacity.auth.dto.UserIdDTO;
import com.team.capacity.auth.dto.UserListQueryDTO;
import com.team.capacity.auth.dto.UserSetStatusDTO;
import com.team.capacity.auth.dto.UserUpdateRolesDTO;
import com.team.capacity.auth.service.UserAccountService;
import com.team.capacity.auth.vo.BatchCreateResultVO;
import com.team.capacity.auth.vo.RoleBriefVO;
import com.team.capacity.auth.vo.UserAccountVO;
import com.team.capacity.auth.vo.UserCreateResultVO;
import com.team.capacity.auth.vo.UserResetPasswordVO;
import com.team.capacity.auth.vo.UserStatsVO;
import com.team.capacity.common.api.PageResult;
import com.team.capacity.common.api.Result;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.validation.Valid;
import java.util.List;

/**
 * 账号管理（需 account:manage）：列表、新建、改角色（多选）、删除、重置密码、启停用、批量建号。
 */
@RestController
@RequestMapping("/udp-aplt/team/user")
@RequirePermission(PermissionCodes.ACCOUNT_MANAGE)
public class UserAccountController {

    private final UserAccountService userAccountService;

    public UserAccountController(UserAccountService userAccountService) {
        this.userAccountService = userAccountService;
    }

    /**
     * 账号分页列表。
     *
     * @param query 查询条件
     * @return 分页结果
     */
    @PostMapping("/list")
    public Result<PageResult<UserAccountVO>> list(@Valid @RequestBody(required = false) UserListQueryDTO query) {
        return Result.ok(userAccountService.list(query == null ? new UserListQueryDTO() : query));
    }

    /**
     * 新建账号。
     *
     * @param dto 账号信息
     * @return 账号 ID 与一次性初始密码
     */
    @PostMapping("/create")
    public Result<UserCreateResultVO> create(@Valid @RequestBody UserCreateDTO dto) {
        return Result.ok(userAccountService.create(dto));
    }

    /**
     * 修改账号角色（多选，可传空数组清空角色）。
     *
     * @param dto 账号与角色列表
     * @return 修改后的角色列表
     */
    @PostMapping("/updateRoles")
    public Result<List<RoleBriefVO>> updateRoles(@Valid @RequestBody UserUpdateRolesDTO dto) {
        return Result.ok(userAccountService.updateRoles(dto));
    }

    /**
     * 物理删除账号（同时清理角色关联，释放账号名与人员绑定）。
     *
     * @param dto 账号 ID
     * @return 空
     */
    @PostMapping("/delete")
    public Result<Void> delete(@Valid @RequestBody UserIdDTO dto) {
        userAccountService.delete(dto.getUserId());
        return Result.ok();
    }

    /**
     * 重置密码。
     *
     * @param dto 账号 ID
     * @return 一次性临时密码
     */
    @PostMapping("/resetPassword")
    public Result<UserResetPasswordVO> resetPassword(@Valid @RequestBody UserIdDTO dto) {
        return Result.ok(userAccountService.resetPassword(dto.getUserId()));
    }

    /**
     * 启用 / 停用账号。
     *
     * @param dto 账号 ID 与状态
     * @return 空
     */
    @PostMapping("/setStatus")
    public Result<Void> setStatus(@Valid @RequestBody UserSetStatusDTO dto) {
        userAccountService.setStatus(dto.getUserId(), dto.getStatus());
        return Result.ok();
    }

    /**
     * 批量创建：为未绑定账号的在岗人员创建 member 账号。
     *
     * @return 创建结果（含一次性初始密码）
     */
    @PostMapping("/batchCreate")
    public Result<BatchCreateResultVO> batchCreate() {
        return Result.ok(userAccountService.batchCreate());
    }

    /**
     * 账号统计（概览卡片）。
     *
     * @return 总数 / 启用 / 停用 / 待改密
     */
    @PostMapping("/stats")
    public Result<UserStatsVO> stats() {
        return Result.ok(userAccountService.stats());
    }

    /**
     * 修改账号绑定人员（personId 为空表示解绑）。
     *
     * @param dto 账号与人员
     * @return 空
     */
    @PostMapping("/bindPerson")
    public Result<Void> bindPerson(@Valid @RequestBody UserBindPersonDTO dto) {
        userAccountService.updatePerson(dto);
        return Result.ok();
    }
}
