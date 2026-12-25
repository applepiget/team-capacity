/**
 * 区间快捷选项的日期换算（本周 / 本月 / 上月）。
 *
 * <p>为什么换算不写在常量文件里：常量应当可以被任何模块安全引用、且不带计算副作用；
 * 而「本周从周几开始」是一个业务口径（本系统按周一起算），改口径只改这一处。</p>
 *
 * <p>为什么不用 moment/dayjs：全站只有这里需要日期算术，为三个函数引入一个日期库
 * 不划算（M-04 的日历页同样是手写，口径保持一致）。</p>
 */

/**
 * 补齐两位。
 * @param {number} value 数值
 * @returns {string} 两位字符串
 */
function pad(value) {
  return value < 10 ? '0' + value : String(value);
}

/**
 * 日期格式化为 yyyy-MM-dd（本地时区，不用 toISOString——后者按 UTC 会差一天）。
 * @param {Date} date 日期
 * @returns {string} yyyy-MM-dd
 */
export function formatDate(date) {
  return date.getFullYear() + '-' + pad(date.getMonth() + 1) + '-' + pad(date.getDate());
}

/**
 * 当前季度起始月份（0 基）：Q1=0、Q2=3、Q3=6、Q4=9。
 * @param {Date} date 日期
 * @returns {number} 起始月份
 */
function quarterStartMonth(date) {
  return Math.floor(date.getMonth() / 3) * 3;
}

/**
 * 按快捷项算出区间（左闭右闭，含首尾）。
 *
 * <p>口径分两类：</p>
 * <ul>
 *   <li><b>日历口径</b>：按自然月 / 自然季度边界取整（如「下季度」= 下季首日 ~ 下季末日）；</li>
 *   <li><b>滚动口径</b>：从今天起算（如「未来 3 个月」= 今天 ~ 第 3 个自然月末），不把已过时间算作可用产能。</li>
 * </ul>
 *
 * @param {string} preset 快捷项标识：
 *   thisWeek / thisMonth / lastMonth / thisQuarter / lastQuarter（人员负载页与产能月度完整周期）；
 *   next3Months / nextMonth / nextQuarter（产能总览前瞻视角）；
 *   thisMonthRemaining / thisQuarterRemaining 保留换算能力以备后续需要
 * @param {Date} [base] 基准日，缺省为今天（单测可注入固定日期）
 * @returns {{ startDate: string, endDate: string }} 区间
 */
export function resolveRange(preset, base) {
  const today = base ? new Date(base.getTime()) : new Date();
  today.setHours(0, 0, 0, 0);
  const year = today.getFullYear();
  const month = today.getMonth();

  if (preset === 'thisWeek') {
    // 周一为一周之始：getDay() 里周日是 0，要单独折成 6
    const offset = today.getDay() === 0 ? 6 : today.getDay() - 1;
    const start = new Date(year, month, today.getDate() - offset);
    const end = new Date(year, month, today.getDate() - offset + 6);
    return { startDate: formatDate(start), endDate: formatDate(end) };
  }

  if (preset === 'lastMonth') {
    // new Date(y, m, 0) 取「上个月最后一天」——跨年（1 月取 0 月）由 Date 自己折算
    const start = new Date(year, month - 1, 1);
    const end = new Date(year, month, 0);
    return { startDate: formatDate(start), endDate: formatDate(end) };
  }

  if (preset === 'thisMonth') {
    // 完整自然月：月初 ~ 月末（产能预览用；人员负载页沿用同名快捷项）
    return { startDate: formatDate(new Date(year, month, 1)), endDate: formatDate(new Date(year, month + 1, 0)) };
  }

  if (preset === 'thisQuarter') {
    // 完整自然季度：季初 ~ 季末（产能预览用）
    const qStart = quarterStartMonth(today);
    return {
      startDate: formatDate(new Date(year, qStart, 1)),
      endDate: formatDate(new Date(year, qStart + 3, 0))
    };
  }

  if (preset === 'lastQuarter') {
    // 上个完整自然季度：上季初 ~ 上季末（qStart 之前 3 个月 ~ qStart 前一天）
    const qStart = quarterStartMonth(today);
    return {
      startDate: formatDate(new Date(year, qStart - 3, 1)),
      endDate: formatDate(new Date(year, qStart, 0))
    };
  }

  if (preset === 'thisMonthRemaining') {
    // 滚动口径：从今天到本月末（不把已过去的日子算作可用产能）
    return { startDate: formatDate(today), endDate: formatDate(new Date(year, month + 1, 0)) };
  }

  if (preset === 'nextMonth') {
    return {
      startDate: formatDate(new Date(year, month + 1, 1)),
      endDate: formatDate(new Date(year, month + 2, 0))
    };
  }

  if (preset === 'thisQuarterRemaining') {
    const qStart = quarterStartMonth(today);
    return { startDate: formatDate(today), endDate: formatDate(new Date(year, qStart + 3, 0)) };
  }

  if (preset === 'nextQuarter') {
    const qStart = quarterStartMonth(today);
    return {
      startDate: formatDate(new Date(year, qStart + 3, 1)),
      endDate: formatDate(new Date(year, qStart + 6, 0))
    };
  }

  if (preset === 'next3Months') {
    // 滚动口径：本月剩余 + 后续两个完整自然月，终点为第 3 个自然月末
    return { startDate: formatDate(today), endDate: formatDate(new Date(year, month + 3, 0)) };
  }

  return { startDate: formatDate(new Date(year, month, 1)), endDate: formatDate(new Date(year, month + 1, 0)) };
}

