/**
 * 表单校验规则工厂（统一使用自定义 validator 回调 Error 实例）。
 *
 * <p>背景：element-ui 2.4.11 自带的规则（required / max 等）由 async-validator 1.8.5 执行，
 * 校验失败时会以「字符串数组」调用内部回调，开发环境因此每次校验失败都在控制台打印
 * `async-validator: Array(1)` 警告。改成自定义 validator 直接 callback(new Error(...)) 后
 * 错误对象不满足其字符串判断，警告自然消失；同时保留 `required: true` 供 el-form-item
 * 显示必填星号。校验口径（空值、空白、长度）与原内置规则保持一致。</p>
 */

/**
 * 必填校验规则。
 *
 * @param {String} message 错误提示文案
 * @param {Object} [options] 选项
 * @param {String} [options.trigger] 触发方式：blur / change，缺省 change
 * @param {Boolean} [options.whitespace] 是否把纯空白字符串也视为空（输入框用）
 * @returns {Object} el-form 规则
 */
export function requiredRule(message, options) {
  const opts = options || {};
  const trigger = opts.trigger || 'change';
  const whitespace = !!opts.whitespace;
  return {
    required: true,
    trigger,
    validator: (rule, value, callback) => {
      const empty = value === undefined || value === null || value === '' ||
        (Array.isArray(value) && value.length === 0) ||
        (whitespace && typeof value === 'string' && value.trim() === '');
      if (empty) {
        callback(new Error(message));
        return;
      }
      callback();
    }
  };
}

/**
 * 最大长度校验规则（值为字符串时按字符数判断）。
 *
 * @param {Number} max 最大长度
 * @param {String} message 错误提示文案
 * @param {String} [trigger] 触发方式，缺省 blur
 * @returns {Object} el-form 规则
 */
export function maxLengthRule(max, message, trigger) {
  return {
    trigger: trigger || 'blur',
    validator: (rule, value, callback) => {
      if (value === undefined || value === null) {
        callback();
        return;
      }
      if (String(value).length > max) {
        callback(new Error(message));
        return;
      }
      callback();
    }
  };
}
