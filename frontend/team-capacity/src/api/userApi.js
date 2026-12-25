import request from '@/plugins/axios';

/**
 * 账号分页列表
 * @param {Object} params { keyword, roleId, status, pageNo, pageSize }
 * @returns {Promise} { code, msg, data: { list, total, pageNo, pageSize } }
 */
export const listUser = params =>
  request.post('/udp-aplt/team/user/list', params);

/**
 * 新建账号（password 留空由系统生成并一次性返回）
 * @param {Object} params { username, password, personId, roleIds, remark }
 * @returns {Promise} { code, msg, data: { userId, username, initialPassword } }
 */
export const createUser = params =>
  request.post('/udp-aplt/team/user/create', params);

/**
 * 修改账号角色（多选全量替换）
 * @param {Object} params { userId, roleIds }
 * @returns {Promise} { code, msg, data: roles[] }
 */
export const updateUserRoles = params =>
  request.post('/udp-aplt/team/user/updateRoles', params);

/**
 * 物理删除账号（同时清理角色关联，释放账号名与人员绑定）
 * @param {Object} params { userId }
 * @returns {Promise} { code, msg, data: null }
 */
export const deleteUser = params =>
  request.post('/udp-aplt/team/user/delete', params);

/**
 * 重置密码（返回一次性临时密码）
 * @param {Object} params { userId }
 * @returns {Promise} { code, msg, data: { userId, tempPassword } }
 */
export const resetUserPassword = params =>
  request.post('/udp-aplt/team/user/resetPassword', params);

/**
 * 启用 / 停用账号
 * @param {Object} params { userId, status }
 * @returns {Promise} { code, msg, data: null }
 */
export const setUserStatus = params =>
  request.post('/udp-aplt/team/user/setStatus', params);

/**
 * 批量创建：为未绑定账号的在岗人员创建 member 账号
 * @returns {Promise} { code, msg, data: { created, accounts: [{ username, personName, initialPassword }] } }
 */
export const batchCreateUser = () =>
  request.post('/udp-aplt/team/user/batchCreate', {});

/**
 * 账号统计（概览卡片）
 * @returns {Promise} { code, msg, data: { total, enabledCount, disabledCount, mustChangePwdCount } }
 */
export const getUserStats = () =>
  request.post('/udp-aplt/team/user/stats', {});

/**
 * 修改账号绑定人员（personId 为空表示解绑）
 * @param {Object} params { userId, personId }
 * @returns {Promise} { code, msg, data: null }
 */
export const bindUserPerson = params =>
  request.post('/udp-aplt/team/user/bindPerson', params);
