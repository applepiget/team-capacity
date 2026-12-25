import request from '@/plugins/axios';

/**
 * 任务列表
 * @param {Object} params { scope, personId, status, milestoneMonth, keyword, pageNo, pageSize, sortBy, sortOrder }
 * @returns {Promise} { code, msg, data: { list, total, pageNo, pageSize } }
 */
export const listTask = params =>
  request.post('/udp-aplt/team/task/list', params);

/**
 * 任务详情（参与人全量）
 * @param {Object} params { taskId }
 * @returns {Promise} { code, msg, data: TaskVO }
 */
export const getTaskDetail = params =>
  request.post('/udp-aplt/team/task/detail', params);

/**
 * 新建任务（仅系统管理员）
 * @param {Object} params 任务字段 + members[]
 * @returns {Promise} { code, msg, data: TaskVO }
 */
export const createTask = params =>
  request.post('/udp-aplt/team/task/create', params);

/**
 * 编辑任务（仅系统管理员），members 为全量覆盖，需带 version
 * @param {Object} params 任务字段 + taskId + version + members[]
 * @returns {Promise} { code, msg, data: TaskVO }
 */
export const updateTask = params =>
  request.post('/udp-aplt/team/task/update', params);

/**
 * 删除任务（仅系统管理员），幂等
 * @param {Object} params { taskId }
 * @returns {Promise} { code, msg, data: null }
 */
export const deleteTask = params =>
  request.post('/udp-aplt/team/task/delete', params);

/**
 * 状态流转：系统管理员 + 任务参与人本人
 * @param {Object} params { taskId, event, reason }
 * @returns {Promise} { code, msg, data: { taskId, status, statusDesc, prevStatus } }
 */
export const changeTaskStatus = params =>
  request.post('/udp-aplt/team/task/changeStatus', params);

/**
 * 调整工作量：系统管理员 + 任务参与人本人（Q-M02-04）
 * 只能改 workload，其余字段不传也不会被改
 * @param {Object} params { taskId, workload, version }
 * @returns {Promise} { code, msg, data: TaskVO }
 */
export const updateTaskWorkload = params =>
  request.post('/udp-aplt/team/task/updateWorkload', params);

/**
 * 里程碑临近（P1 · API-12）：窗口内到期的节点，一任务一条
 * days 不传则取系统配置的「里程碑临近天数」，响应会回显实际生效的 days
 * @param {Object} params { days }　days 取值 0~30
 * @returns {Promise} { code, msg, data: { days, list: [{ taskId, taskNo, taskName, milestoneType, milestoneTypeDesc, milestoneDate, daysLeft, status, statusDesc }] } }
 */
export const getMilestoneUpcoming = params =>
  request.post('/udp-aplt/team/task/milestoneUpcoming', params);

/**
 * 版本交付统计（P1 · API-22）：按里程碑日期所在月分桶，固定 12 桶
 * @param {Object} params { year }　不传则取当前年
 * @returns {Promise} { code, msg, data: { year, totalFtCount, totalReleaseCount, totalProdCount, buckets: [{ month, ftCount, ftWorkload, releaseCount, releaseWorkload, prodCount, prodWorkload }] } }
 */
export const getDeliveryStats = params =>
  request.post('/udp-aplt/team/task/deliveryStats', params);

/**
 * 批量删除任务（仅系统管理员）：逻辑删除并释放任务名，单次最多 200 条
 * @param {Object} params { taskIds: [] }
 * @returns {Promise} { code, msg, data: { successCount, failedCount, failed: [{ id, name, code, msg }] } }
 */
export const batchDeleteTasks = params =>
  request.post('/udp-aplt/team/task/batchDelete', params);

/**
 * 批量编辑任务（仅系统管理员）：只修改传入的字段，未传字段保持不变；不含状态与任务编号
 * @param {Object} params { taskIds: [], priority?, taskCategory?, taskType?, leadDeptName?, leadProductName?, plannedBatch?, implDeptName?, implTeamName? }
 * @returns {Promise} { code, msg, data: { successCount, failedCount, failed: [{ id, name, code, msg }] } }
 */
export const batchUpdateTasks = params =>
  request.post('/udp-aplt/team/task/batchUpdate', params);
