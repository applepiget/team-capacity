import request from '@/plugins/axios';

/**
 * 账号密码登录
 * @param {Object} params { username, password }
 * @returns {Promise} { code, msg, data: { token, expiresAt, userId, username, personId, personName, roles, permissions, dataScope, mustChangePwd } }
 */
export const login = params =>
  request.post('/udp-aplt/team/auth/login', params);

/**
 * 当前登录用户信息与权限（不含令牌）
 * @returns {Promise} { code, msg, data: LoginVO }
 */
export const getMe = () =>
  request.post('/udp-aplt/team/auth/me', {});

/**
 * 修改本人密码
 * @param {Object} params { oldPassword, newPassword }
 * @returns {Promise} { code, msg, data: null }
 */
export const changePassword = params =>
  request.post('/udp-aplt/team/auth/changePassword', params);

/**
 * 登出（无状态令牌，仅记日志）
 * @returns {Promise} { code, msg, data: null }
 */
export const logout = () =>
  request.post('/udp-aplt/team/auth/logout', {});
