/**
 * 批量操作结果反馈（删除 / 编辑共用）。
 *
 * <p>后端批量接口允许部分成功：返回 { successCount, failedCount, failed[] }。
 * 只提示「操作成功」会把失败项吞掉——用户以为全删了，刷新后它们又出现。
 * 因此约定：全部成功走轻提示（toast），出现失败明细时必须弹窗逐条列出，让人能照着处理。</p>
 */

/**
 * 转义 HTML：失败明细里的名称来自用户输入，拼进弹窗 HTML 前必须转义
 * @param {String} text 原始文本
 * @returns {String} 转义后的文本
 */
export function escapeHtml(text) {
  return String(text === null || text === undefined ? '' : text)
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;')
    .replace(/'/g, '&#39;');
}

/**
 * 展示批量操作结果。
 * @param {Object} vm 组件实例（使用其 $message / $alert）
 * @param {Object} data 后端 BatchResultVO，可能为 null
 * @param {String} action 动作文案，如「删除」「编辑」
 * @returns {Boolean} 是否全部成功
 */
export function notifyBatchResult(vm, data, action) {
  const successCount = (data && data.successCount) || 0;
  const failed = (data && data.failed) || [];
  if (!failed.length) {
    vm.$message.success('已' + action + ' ' + successCount + ' 项');
    return true;
  }
  const lines = failed
    .map(item => {
      const name = item.name ? escapeHtml(item.name) + '（' + escapeHtml(item.id) + '）' : escapeHtml(item.id);
      return '• ' + name + '：' + escapeHtml(item.msg || '操作失败');
    })
    .join('<br>');
  const html = '<p>成功 ' + successCount + ' 项，失败 ' + failed.length + ' 项：</p><p>' + lines + '</p>';
  vm.$alert(html, '部分数据未完成' + action, {
    dangerouslyUseHTMLString: true,
    confirmButtonText: '知道了',
    type: 'warning'
  }).catch(() => {});
  return false;
}
