import request from '@/plugins/axios';

/**
 * 区间产能对比与预警（API-13，全体登录用户）
 * 五个数值与明细全部由服务端算好，前端只做格式化（方案 §6.5）
 * @param {Object} params { startDate: 'yyyy-MM-dd', endDate: 'yyyy-MM-dd' }
 * @returns {Promise} { code, msg, data: {
 *   startDate, endDate, dayCount, workdayCount, capacityPersonCount,
 *   saturationFactor, onlineExcluded, includedStatus, taskCount,
 *   workload, capacity, gap, gapRatio, alertLevel, alertLevelDesc, breakdown } }
 */
export const getCapacitySummary = params => request.post('/udp-aplt/team/capacity/summary', params);

/**
 * 月度产能趋势（API-14，仅系统管理员）
 * @param {Object} params { months: 1~12, endMonth?: 'yyyy-MM' }
 * @returns {Promise} { code, msg, data: { months, items: [{ month, workdayCount,
 *   workload, capacity, gap, gapRatio, alertLevel, alertLevelDesc }] } }
 */
export const getCapacityTrend = params => request.post('/udp-aplt/team/capacity/trend', params);
