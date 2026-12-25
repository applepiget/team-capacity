package com.team.capacity.auth.service;

import com.team.capacity.auth.dto.LoginDTO;
import com.team.capacity.auth.dto.PasswordChangeDTO;
import com.team.capacity.auth.vo.LoginVO;

/**
 * 认证服务：账号密码登录、当前用户、修改密码、登出。
 */
public interface AuthService {

    /**
     * 账号密码登录，签发带有效期的令牌。
     *
     * @param loginDTO 账号与密码
     * @return 令牌与身份、多角色、权限点并集、数据范围
     */
    LoginVO login(LoginDTO loginDTO);

    /**
     * 当前登录用户信息（来自请求上下文，不含令牌）。
     *
     * @return 当前用户身份与权限
     */
    LoginVO me();

    /**
     * 修改本人密码：校验原密码与新密码策略，令牌版本 +1 使旧令牌失效。
     *
     * @param dto 原密码与新密码
     */
    void changePassword(PasswordChangeDTO dto);

    /**
     * 登出（无状态令牌，仅记录日志，前端清除本地登录态）。
     */
    void logout();
}
