/**
 * 产能模块的展示格式化：只做「把接口值变成字符串」，不含任何口径计算。
 *
 * <p>为什么单独一个文件：产能三页（总览 / 人员负载 / 月度趋势）都要显示
 * 「1 位小数」「缺口带符号」「null 显示 —」。这三件事在三个页面各写一遍时，
 * 只要有一页把 `null` 格式化成 `0.0`，就会出现「无产能」被读成「没有缺口」的错结论。</p>
 *
 * <p>阈值与级别判定<b>不在这里</b>：级别由后端下发（`alertLevel`），
 * 本文件只提供「级别码 → 配色 class」的映射，禁止出现 `if (ratio > 10)`。</p>
 */

/**
 * 固定 1 位小数，空值按 0 处理（用于「工作量 / 产能 / 缺口」这类一定有值的字段）。
 * @param {*} value 原始值
 * @returns {string} 如 150.3
 */
export function fmtDecimal(value) {
  if (value === null || value === undefined || value === '') {
    return '0.0';
  }
  return Number(value).toFixed(1);
}

/**
 * 缺口带符号：正数显式加「+」，让「超载」与「富余」一眼可分。
 * 负号用 U+2212（−）而不是连字符，宽度与「+」一致，纵向排列时不会错位。
 * @param {*} value 缺口
 * @returns {string} 如 +18.3 / −14.7 / 0.0
 */
export function fmtGap(value) {
  const num = Number(value || 0);
  if (num > 0) {
    return '+' + num.toFixed(1);
  }
  if (num < 0) {
    return '−' + Math.abs(num).toFixed(1);
  }
  return '0.0';
}

/**
 * 百分比文本：产能为 0 时后端给 null，此处显示「—」。
 * 绝不退化成「0%」——那会被读成「没有缺口」，与「算不出占比」是两件事。
 * @param {*} value 百分数（13.9 表示 13.9%）
 * @returns {string} 如 13.9% / —
 */
export function fmtRatio(value) {
  if (value === null || value === undefined || value === '') {
    return '—';
  }
  return Number(value).toFixed(1) + '%';
}

/**
 * 级别码 → 语义 class（normal / warn / danger），只用于拼接样式类名。
 * @param {number} level 1 正常 / 2 提醒 / 3 预警
 * @returns {string} class 后缀
 */
export function levelClass(level) {
  if (level === 3) {
    return 'danger';
  }
  if (level === 2) {
    return 'warn';
  }
  return 'normal';
}
