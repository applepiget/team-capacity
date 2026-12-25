/**
 * 数据交换（M-06）的常量：状态机、上限、硬文案。
 *
 * 文案集中在这里而不是散在模板里，是因为「本批未写入任何任务」这类句子
 * 是**承诺**：它必须与后端「任一行失败则整批不写」的行为一致。
 * 散在三个组件里各写一遍，改行为时必然漏改一处，用户就会以为「部分行可能已写入」。
 */

/** 导入弹窗的状态机 */
export const IMPORT_STATE = {
  /** 未选文件 */
  PICK: 'pick',
  /** 已选文件，待开始导入 */
  READY: 'ready',
  /** 上传解析中 */
  UPLOADING: 'uploading',
  /** 全部成功 */
  SUCCESS: 'success',
  /** 文件级失败：一句话 */
  FILE_ERROR: 'fileError',
  /** 行级失败：表格 */
  ROW_ERROR: 'rowError'
};

/** 与后端一致的硬上限，用于前端提前拦截，减少一次无效上传 */
export const EXCHANGE_LIMITS = {
  /** 单次最多数据行（R-X05） */
  MAX_ROWS: 500,
  /** 文件大小上限 MB（R-X05） */
  MAX_FILE_MB: 5,
  /** 导出行数上限（R-X17） */
  MAX_EXPORT_ROWS: 10000,
  /** 失败明细最多回显条数 */
  MAX_FAILED_SHOWN: 100
};

/** 硬文案：与后端 / UI 稿逐字一致 */
export const EXCHANGE_TEXT = {
  /** 行级失败时的标题：这是本模块最重要的一句承诺 */
  NOT_WRITTEN: '本批未写入任何任务',
  /** 跳过原因（任务编号/名称允许重复后，导入不再跳过，保留字段兼容旧响应） */
  SKIPPED_REASON: '未导入',
  /** 模板下载失败 */
  TEMPLATE_FAILED: '模板下载失败，请稍后重试'
};
