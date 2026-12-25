package com.team.capacity.auth.controller;

import com.team.capacity.auth.annotation.RequirePermission;
import com.team.capacity.auth.constant.PermissionCodes;
import com.team.capacity.auth.dto.LoginDTO;
import com.team.capacity.auth.dto.PasswordChangeDTO;
import com.team.capacity.auth.service.AuthService;
import com.team.capacity.auth.vo.LoginVO;
import com.team.capacity.common.api.Result;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.validation.Valid;

/**
 * 认证入口：登录（白名单）、当前用户、修改密码、登出。
 */
@RestController
@RequestMapping("/udp-aplt/team/auth")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    /**
     * 账号密码登录，签发带有效期的令牌。
     *
     * @param loginDTO 账号与密码
     * @return 令牌与身份、多角色、权限点、数据范围
     */
    @PostMapping("/login")
    public Result<LoginVO> login(@Valid @RequestBody LoginDTO loginDTO) {
        return Result.ok(authService.login(loginDTO));
    }

    /**
     * 当前登录用户信息与权限（刷新页面时获取最新权限）。
     *
     * @return 当前用户；不含令牌
     */
    @RequirePermission(PermissionCodes.LOGIN)
    @PostMapping("/me")
    public Result<LoginVO> me() {
        return Result.ok(authService.me());
    }

    /**
     * 修改本人密码。
     *
     * @param dto 原密码与新密码
     * @return 空
     */
    @RequirePermission(PermissionCodes.LOGIN)
    @PostMapping("/changePassword")
    public Result<Void> changePassword(@Valid @RequestBody PasswordChangeDTO dto) {
        authService.changePassword(dto);
        return Result.ok();
    }

    /**
     * 登出。
     *
     * @return 空
     */
    @RequirePermission(PermissionCodes.LOGIN)
    @PostMapping("/logout")
    public Result<Void> logout() {
        authService.logout();
        return Result.ok();
    }
}
