import request from '@/plugins/axios';

/**
 * 人员列表：登录页成员下拉与人员管理页共用（白名单接口）
 * @param {Object} params { personType, status, keyword, pageNo, pageSize, sortBy, sortOrder }
 * @returns {Promise} { code, msg, data: { list, total, pageNo, pageSize } }
 */
export const listPerson = params =>
  request.post('/udp-aplt/team/person/list', params);

/**
 * 人员统计：在岗自有 / 在岗外援 / 计产能人数
 * @returns {Promise} { code, msg, data: { activeOwnCount, activeOutsourceCount, capacityCount } }
 */
export const getPersonStats = () =>
  request.post('/udp-aplt/team/person/stats', {});

/**
 * 新增人员（仅系统管理员）
 * @param {Object} params { personName, personType, status, capacityFlag, remark }
 * @returns {Promise} { code, msg, data: PersonVO }
 */
export const createPerson = params =>
  request.post('/udp-aplt/team/person/create', params);

/**
 * 编辑人员（仅系统管理员），整体覆盖可编辑字段
 * @param {Object} params { personId, personName, personType, status, capacityFlag, remark }
 * @returns {Promise} { code, msg, data: PersonVO }
 */
export const updatePerson = params =>
  request.post('/udp-aplt/team/person/update', params);

/**
 * 删除人员（仅系统管理员）：存在任务关联时返回 1006
 * @param {Object} params { personId }
 * @returns {Promise} { code, msg, data: null }
 */
export const deletePerson = params =>
  request.post('/udp-aplt/team/person/delete', params);

/**
 * 批量删除人员（仅系统管理员）：被任务引用的人员返回失败明细（1006），其余继续删除；单次最多 200 条
 * @param {Object} params { personIds: [] }
 * @returns {Promise} { code, msg, data: { successCount, failedCount, failed: [{ id, name, code, msg }] } }
 */
export const batchDeletePersons = params =>
  request.post('/udp-aplt/team/person/batchDelete', params);

/**
 * 批量编辑人员（仅系统管理员）：只修改传入的字段，未传字段保持不变
 * @param {Object} params { personIds: [], personType?, status?, capacityFlag? }
 * @returns {Promise} { code, msg, data: { successCount, failedCount, failed: [{ id, name, code, msg }] } }
 */
export const batchUpdatePersons = params =>
  request.post('/udp-aplt/team/person/batchUpdate', params);
