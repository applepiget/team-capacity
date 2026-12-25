import request from '@/plugins/axios';
import downloadFile from '@/utils/download';

/**
 * 数据交换接口（API-23 ~ API-26），四条都仅系统管理员可调。
 *
 * 三个下载接口走 `downloadFile`：它们成功时是二进制、失败时是 JSON 信封 + HTTP 200，
 * 直接 `request.post` 会把失败当成成功（详见 utils/download.js 注释）。
 */

/**
 * API-23 模板下载
 * @returns {Promise<void>} 成功即已触发下载
 */
export const downloadTaskTemplate = () =>
  downloadFile('/udp-aplt/team/exchange/taskTemplate', {}, 'task-template.xlsx');

/**
 * API-24 任务导入
 * @param {FormData} formData 含字段 file
 * @returns {Promise} { code, msg, data: { fileName, total, created, skipped, skippedNames, failed, failedCount } }
 *                   code=2004 表示行级失败（data 里有 failed 明细）
 */
export const importTasks = formData =>
  request.post('/udp-aplt/team/exchange/taskImport', formData, {
    headers: { 'Content-Type': 'multipart/form-data' }
  });

/**
 * API-25 任务导出
 * @param {Object} params 与列表接口同一套筛选，pageNo/pageSize 会被后端忽略
 * @returns {Promise<void>} 成功即已触发下载
 */
export const downloadTaskExport = params =>
  downloadFile('/udp-aplt/team/exchange/taskExport', params, 'task-export.xlsx');

/**
 * API-26 全量备份导出
 * @returns {Promise<void>} 成功即已触发下载
 */
export const downloadBackup = () =>
  downloadFile('/udp-aplt/team/exchange/backupExport', {}, 'team-capacity-backup.xlsx');
