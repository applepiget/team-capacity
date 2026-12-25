import request from '@/plugins/axios';

/**
 * 角色列表（含绑定账号数、权限点数）
 * @returns {Promise} { code, msg, data: RoleVO[] }
 */
export const listRole = () =>
  request.post('/udp-aplt/team/role/list', {});

/**
 * 角色详情 + 已勾选权限点
 * @param {Object} params { roleId }
 * @returns {Promise} { code, msg, data: RoleDetailVO }
 */
export const getRoleDetail = params =>
  request.post('/udp-aplt/team/role/detail', params);

/**
 * 权限点分组树
 * @returns {Promise} { code, msg, data: [{ groupCode, groupName, permissions: [{ permCode, permName, description }] }] }
 */
export const getPermissionTree = () =>
  request.post('/udp-aplt/team/role/permissionTree', {});

/**
 * 启用角色精简列表（账号管理页角色下拉，登录即可）
 * @returns {Promise} { code, msg, data: [{ roleId, roleCode, roleName, isSystem }] }
 */
export const getRoleOptions = () =>
  request.post('/udp-aplt/team/role/options', {});

/**
 * 新建自定义角色
 * @param {Object} params { roleCode, roleName, description, dataScope, permissionCodes }
 * @returns {Promise} { code, msg, data: RoleDetailVO }
 */
export const createRole = params =>
  request.post('/udp-aplt/team/role/create', params);

/**
 * 更新角色基本信息与权限点
 * @param {Object} params { roleId, roleName, description, dataScope, permissionCodes }
 * @returns {Promise} { code, msg, data: null }
 */
export const updateRole = params =>
  request.post('/udp-aplt/team/role/update', params);

/**
 * 启用 / 停用自定义角色
 * @param {Object} params { roleId, status }
 * @returns {Promise} { code, msg, data: null }
 */
export const setRoleStatus = params =>
  request.post('/udp-aplt/team/role/setStatus', params);

/**
 * 删除自定义角色
 * @param {Object} params { roleId }
 * @returns {Promise} { code, msg, data: null }
 */
export const deleteRole = params =>
  request.post('/udp-aplt/team/role/delete', params);
