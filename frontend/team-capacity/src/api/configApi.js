import request from '@/plugins/axios';

/**
 * 读取配置（全体登录用户）
 * @returns {Promise} { code, msg, data: { saturationFactor, onlineExcluded, nearDays, updatedAt, updatedBy } }
 */
export const getConfig = () => request.post('/udp-aplt/team/config/get', {});

/**
 * 保存配置（仅系统管理员）：整体覆盖，三个字段全传
 * @param {Object} params { saturationFactor, onlineExcluded, nearDays }
 * @returns {Promise} { code, msg, data: 与 getConfig 同结构 }
 */
export const saveConfig = params => request.post('/udp-aplt/team/config/save', params);

/**
 * 按年月读整月日历（全体登录用户）：整月铺平，一天一行，判定结果由服务端给
 * @param {Object} params { year, month }
 * @returns {Promise} { code, msg, data: { year, month, workdayCount, restDayCount, days } }
 */
export const getCalendar = params => request.post('/udp-aplt/team/config/calendarList', params);

/**
 * 批量保存日历例外日（仅系统管理员）：只提交变更格
 * @param {Object} params { year, month, days: [{ calendarDate, dayType, remark }] }
 *        dayType：0 回到默认 / 1 设为工作日 / 2 设为休息日
 * @returns {Promise} { code, msg, data: 保存后的整月视图 }
 */
export const saveCalendar = params => request.post('/udp-aplt/team/config/calendarSave', params);
