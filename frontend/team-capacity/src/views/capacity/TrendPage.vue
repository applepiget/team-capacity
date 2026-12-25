<template>
  <div class="page">
    <h2 class="page-title">月度趋势</h2>

    <div class="toolbar">
      <span class="filter-label">时间区间</span>
      <el-radio-group v-model="selectedOption" size="small" @change="onOptionChange">
        <el-radio-button v-for="item in rangeOptions" :key="item.value" :label="item.value">
          {{ item.label }}
        </el-radio-button>
      </el-radio-group>
      <el-button size="small" :loading="loading" @click="load">刷新</el-button>
      <span class="text-muted">历史窗口截至当前月，前瞻窗口从当月起算，均按月展示完整自然月</span>
    </div>

    <div v-loading="loading" class="panel">
      <div class="panel-head">
        <h3 class="panel-title">已排期与理论产能</h3>
        <div class="legend">
          <span><i class="dot dot-workload" />已排期工作量</span>
          <span><i class="dot dot-capacity" />理论产能</span>
        </div>
      </div>

      <div v-if="points.length" class="chart" role="img" :aria-label="chartAriaLabel">
        <div v-for="point in points" :key="point.month" class="chart-col">
          <div class="chart-bars">
            <div
              class="bar bar-workload"
              :style="barStyle(point.workload)"
              :title="point.month + ' 已排期 ' + fmt(point.workload) + ' 人天'"
            />
            <div
              class="bar bar-capacity"
              :style="barStyle(point.capacity)"
              :title="point.month + ' 理论产能 ' + fmt(point.capacity) + ' 人天'"
            />
          </div>
        </div>
      </div>

      <!-- 横轴逐柱标出年份与月份，避免只看「7月」分不清是哪一年 -->
      <div v-if="points.length" class="chart-axis">
        <span v-for="point in points" :key="point.month" class="axis-item">
          <em class="axis-year">{{ axisYear(point.month) }}</em>
          <b class="axis-month">{{ axisMonth(point.month) }}</b>
        </span>
      </div>

      <!-- 只数「几个月是这个级别」，不对工作量求和：缺口率的分母逐月不同，相加没有业务含义 -->
      <div v-if="data" class="dist">
        <span v-for="item in distribution" :key="item.level" class="dist-item" :class="'dist-' + levelClassOf(item.level)">
          {{ item.label }} {{ item.count }} 个月
        </span>
        <span class="dist-unit">按月计数 · 不是合计</span>
      </div>
    </div>

    <div class="panel panel-gap">
      <div class="panel-head">
        <h3 class="panel-title">逐月明细</h3>
        <span class="text-muted">单位：人天 · 缺口率 %</span>
      </div>

      <el-table v-if="data || loading || loadError" :data="points" border size="small">
        <template slot="empty">
          <table-empty
            :loading="loading"
            :error="loadError"
            error-title="月度趋势加载失败"
            empty-text="这段时间没有可展示的月份"
            empty-hint="逐月明细固定返回所选月份数（无任务的月份也会给出 0），若整表为空通常说明月份参数异常，请重试。"
            @retry="load"
          />
        </template>
        <el-table-column label="月份" width="110">
          <template slot-scope="scope"><span class="num">{{ scope.row.month }}</span></template>
        </el-table-column>
        <el-table-column label="工作日" width="88" align="right">
          <template slot-scope="scope">{{ scope.row.workdayCount }}</template>
        </el-table-column>
        <el-table-column label="已排期工作量" align="right">
          <template slot-scope="scope">{{ fmt(scope.row.workload) }}</template>
        </el-table-column>
        <el-table-column label="理论产能" align="right">
          <template slot-scope="scope">{{ fmt(scope.row.capacity) }}</template>
        </el-table-column>
        <el-table-column label="缺口" align="right">
          <template slot-scope="scope">{{ signed(scope.row.gap) }}</template>
        </el-table-column>
        <el-table-column label="缺口率" width="110" align="right">
          <template slot-scope="scope">{{ ratioText(scope.row.gapRatio) }}</template>
        </el-table-column>
        <el-table-column label="级别" width="100">
          <template slot-scope="scope">
            <el-tag :type="tagTypeOf(scope.row)" size="small">{{ scope.row.alertLevelDesc }}</el-tag>
          </template>
        </el-table-column>
      </el-table>

      <p v-if="data" class="footnote">
        窗口：{{ rangeText }}，共 {{ data.months }} 个月。理论产能 = 计产能人数 × 当月工作日 × 饱和度系数，
        人数与系数取当期配置；逐月工作日不同，所以产能逐月不同。
        <span v-if="allIdle">这段时间每个月都没有已排期任务，产能全部是富余（缺口为负），这是真实结论而非空数据。</span>
      </p>
    </div>
  </div>
</template>

<script>
import { getCapacityTrend } from '@/api/capacityApi';
import { ALERT_LEVEL_MAP, CODE_SUCCESS } from '@/constants';
import { fmtDecimal, fmtGap, fmtRatio, levelClass } from './format';
import TableEmpty from '@/components/TableEmpty.vue';

/** 历史窗口：截至当前月往前 N 个完整月（endMonth 留空，由服务端取当前月） */
const HISTORY_OPTIONS = [
  { value: 'last3', label: '过去 3 个月', months: 3, forward: false },
  { value: 'last6', label: '过去 6 个月', months: 6, forward: false },
  { value: 'last12', label: '过去 12 个月', months: 12, forward: false }
];

/** 前瞻窗口：从当月起算，连续展示 N 个完整自然月 */
const FORWARD_OPTIONS = [
  { value: 'next3', label: '未来 3 个月', months: 3, forward: true },
  { value: 'next6', label: '未来 6 个月', months: 6, forward: true },
  { value: 'next12', label: '未来 12 个月', months: 12, forward: true }
];

const RANGE_OPTIONS = HISTORY_OPTIONS.concat(FORWARD_OPTIONS);

/**
 * 月度趋势（`/capacity/trend`，P2 · API-14，仅系统管理员 —— PRD §12）。
 *
 * <p>三件纪律：</p>
 * <ol>
 *   <li><b>不补空月</b>：后端 `items` 长度严格等于 `months`，无任务月给 0，前端直接按数组渲染；</li>
 *   <li><b>不加总</b>：缺口率分母逐月不同，相加无意义；要看整段回产能总览选区间；</li>
 *   <li><b>级别不靠柱色</b>：柱只承载量，级别由标签与文案承载（ui.md §1.4）。</li>
 * </ol>
 */
export default {
  name: 'TrendPage',
  components: { TableEmpty },
  data() {
    return {
      months: 6,
      // 截止月 yyyy-MM：历史区间留空由服务端取当前月，前瞻区间按「当月 + N − 1」算出（无需手动选择）
      endMonth: null,
      // 当前选中的区间标识（last3/6/12 或 next3/6/12）
      selectedOption: 'last6',
      rangeOptions: RANGE_OPTIONS,
      loading: false,
      loadError: '',
      data: null
    };
  },
  computed: {
    /**
     * 趋势点：未加载时为空数组，图表区不渲染（由 v-loading 遮罩承担状态）。
     * @returns {Array} 逐月数据点
     */
    points() {
      return this.data && this.data.items ? this.data.items : [];
    },

    /**
     * 柱高基准：窗口内两个量的最大值，至少 1（避免除零）。
     * @returns {number} 基准值
     */
    maxValue() {
      let max = 0;
      this.points.forEach(point => {
        max = Math.max(max, Number(point.workload) || 0, Number(point.capacity) || 0);
      });
      return Math.max(max, 1);
    },

    /**
     * 级别分布：按月计数（分类计数，不是数值合计）。
     * @returns {Array} [{ level, label, count }]
     */
    distribution() {
      const counts = { 1: 0, 2: 0, 3: 0 };
      this.points.forEach(point => {
        const level = point.alertLevel || 1;
        counts[level] = (counts[level] || 0) + 1;
      });
      return [1, 2, 3].map(level => ({
        level,
        label: (ALERT_LEVEL_MAP[level] || ALERT_LEVEL_MAP[1]).label,
        count: counts[level] || 0
      }));
    },

    /**
     * 是否每个月都没排期（真实结论，需在脚注里说明，避免被当成空态）。
     * @returns {boolean} 是否全为零
     */
    allIdle() {
      return this.points.length > 0 && this.points.every(point => !Number(point.workload));
    },

    /**
     * 窗口文案：首末月 + 月数。
     * @returns {string} 如 2025-10 ~ 2026-03
     */
    rangeText() {
      if (!this.points.length) {
        return '—';
      }
      return this.points[0].month + ' ~ ' + this.points[this.points.length - 1].month;
    },

    /**
     * 图表的文字替代：读屏用户先听结论，细节去明细表。
     * @returns {string} aria-label
     */
    chartAriaLabel() {
      if (!this.points.length) {
        return '月度产能趋势加载中';
      }
      const peak = this.points.reduce((worst, point) => {
        const ratio = point.gapRatio === null || point.gapRatio === undefined ? -999 : Number(point.gapRatio);
        const worstRatio = worst.gapRatio === null || worst.gapRatio === undefined ? -999 : Number(worst.gapRatio);
        return ratio > worstRatio ? point : worst;
      }, this.points[0]);
      const peakText = peak.gapRatio === null || peak.gapRatio === undefined
        ? '缺口率不可计算'
        : '超出 ' + this.fmt(peak.gapRatio) + '%';
      return this.rangeText + ' 共 ' + this.points.length + ' 个月；缺口最大的是 ' + peak.month + '，' + peakText;
    }
  },
  created() {
    this.load();
  },
  methods: {
    /**
     * 切换时间区间：历史窗口改 months 并重置截止月（交给服务端取当前月）；
     * 前瞻窗口从当月起算 N 个完整自然月，截止月 = 当月 + N − 1。
     * @param {string} value 区间标识 last3/6/12 或 next3/6/12
     */
    onOptionChange(value) {
      const option = RANGE_OPTIONS.find(item => item.value === value);
      if (!option) {
        return;
      }
      this.months = option.months;
      this.endMonth = option.forward ? this.forwardEndMonth(option.months) : null;
      this.load();
    },

    /**
     * 从当月起算 N 个月的截止月（yyyy-MM）。例：2026-12 选 3 个月 → 2027-02。
     * @param {number} months 月份数（≥1）
     * @returns {string} yyyy-MM
     */
    forwardEndMonth(months) {
      const now = new Date();
      const end = new Date(now.getFullYear(), now.getMonth() + months - 1, 1);
      const mm = end.getMonth() + 1;
      return end.getFullYear() + '-' + (mm < 10 ? '0' + mm : String(mm));
    },

    load() {
      this.loading = true;
      this.loadError = '';
      // 只传非空值：endMonth 为空时交给服务端取当前月，前端不猜
      const payload = { months: this.months };
      if (this.endMonth) {
        payload.endMonth = this.endMonth;
      }
      getCapacityTrend(payload)
        .then(res => {
          if (res.code === CODE_SUCCESS) {
            this.data = res.data;
            return;
          }
          this.data = null;
          this.loadError = res.msg || '服务返回异常，请稍后重试';
        })
        .catch(() => {
          this.data = null;
          this.loadError = '网络异常，请检查后端服务是否已启动';
        })
        .then(() => {
          this.loading = false;
        });
    },

    /**
     * 柱高：非零值至少 2px，否则「有 0.5 人天」和「0」在视觉上没区别。
     * @param {number|string} value 数值
     * @returns {Object} style
     */
    barStyle(value) {
      const num = Number(value) || 0;
      if (num <= 0) {
        return { height: '0' };
      }
      const percent = Math.min((num / this.maxValue) * 100, 100);
      return { height: 'max(' + percent.toFixed(2) + '%, 2px)' };
    },

    /**
     * 类目轴文案：12 个月时完整「yyyy-MM」太挤，只留月份，年份由脚注窗口给出。
     * @param {string} month yyyy-MM
     * @returns {string} 如 10月
     */
    /**
     * 横轴年份：取 yyyy-MM 的年份部分，展示为「2026年」；格式异常时退回原值。
     * @param {string} month yyyy-MM
     * @returns {string} 如 2026年
     */
    axisYear(month) {
      const parts = String(month).split('-');
      return parts.length === 2 ? parts[0] + '年' : month;
    },

    /**
     * 横轴月份：取 yyyy-MM 的月份部分，展示为「7月」；格式异常时返回空串。
     * @param {string} month yyyy-MM
     * @returns {string} 如 7月
     */
    axisMonth(month) {
      const parts = String(month).split('-');
      return parts.length === 2 ? Number(parts[1]) + '月' : '';
    },

    /**
     * @param {*} value 数值
     * @returns {string} 1 位小数
     */
    fmt(value) {
      return fmtDecimal(value);
    },

    /**
     * @param {*} value 缺口
     * @returns {string} 带符号 1 位小数
     */
    signed(value) {
      return fmtGap(value);
    },

    /**
     * @param {*} value 缺口率
     * @returns {string} 如 13.9% / —
     */
    ratioText(value) {
      return fmtRatio(value);
    },

    /**
     * 级别码 → el-tag type，只取常量表（用 tagType 而非 alertType：
     * el-tag 没有 `error` 这一档，传错只会静默渲染成灰色标签）。
     * @param {Object} row 行数据
     * @returns {string} el-tag type
     */
    tagTypeOf(row) {
      const meta = ALERT_LEVEL_MAP[row.alertLevel] || ALERT_LEVEL_MAP[1];
      return meta.tagType;
    },

    /**
     * 级别分布标签的 class 后缀（normal / warn / danger）。
     * @param {number} level 级别
     * @returns {string} class 后缀
     */
    levelClassOf(level) {
      return levelClass(level);
    }
  }
};
</script>

<style scoped>
.toolbar {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: var(--space-3);
  margin-bottom: var(--space-4);
}

.filter-label {
  font-size: var(--text-sm);
  line-height: var(--lh-sm);
  color: var(--color-neutral-600);
}

.panel-gap {
  margin-top: var(--space-4);
}

.panel-head {
  display: flex;
  flex-wrap: wrap;
  align-items: baseline;
  justify-content: space-between;
  gap: var(--space-3);
  margin-bottom: var(--space-4);
}

.panel-title {
  margin: 0;
  font-size: var(--text-h4);
  line-height: var(--lh-h4);
  font-weight: 600;
  color: var(--color-neutral-900);
}

.legend {
  display: flex;
  align-items: center;
  gap: var(--space-4);
  font-size: var(--text-caption);
  line-height: var(--lh-caption);
  color: var(--color-neutral-600);
}

.dot {
  display: inline-block;
  width: 8px;
  height: 8px;
  margin-right: var(--space-1);
  border-radius: var(--radius-xs);
}

.dot-workload {
  background-color: var(--color-primary-500);
}

.dot-capacity {
  background-color: var(--color-info);
}

/* 图表区固定 220px：数据到达前后高度一致，避免加载完成时页面跳动 */
.chart {
  display: flex;
  align-items: flex-end;
  gap: var(--space-3);
  height: 220px;
  padding: var(--space-4) var(--space-2) 0;
  border-bottom: 1px solid var(--color-neutral-200);
}

.chart-col {
  flex: 1 1 0;
  min-width: 0;
  height: 100%;
  display: flex;
  align-items: flex-end;
  justify-content: center;
}

.chart-bars {
  display: flex;
  align-items: flex-end;
  justify-content: center;
  gap: 3px;
  width: 100%;
  height: 100%;
}

.bar {
  width: 12px;
  border-radius: var(--radius-xs) var(--radius-xs) 0 0;
  transition: height 0.2s ease;
}

/* 两色只区分系列，不承载级别语义 */
.bar-workload {
  background-color: var(--color-primary-500);
}

.bar-capacity {
  background-color: var(--color-info);
}

.chart-axis {
  display: flex;
  gap: var(--space-3);
  padding: var(--space-3) var(--space-2) 0;
}

.chart-axis .axis-item {
  flex: 1 1 0;
  min-width: 0;
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 1px;
  font-variant-numeric: tabular-nums;
  white-space: nowrap;
}

/* 年份 / 月份两行都读得清：年份 13px 深灰加粗，月份 15px 近黑加粗，与浅灰图表底色拉开对比 */
.chart-axis .axis-year {
  font-style: normal;
  font-size: var(--text-sm);
  line-height: var(--lh-sm);
  font-weight: 600;
  color: var(--color-neutral-600);
}

.chart-axis .axis-month {
  font-size: 15px;
  line-height: 22px;
  font-weight: 700;
  color: var(--color-neutral-900);
}

.dist {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: var(--space-3);
  margin-top: var(--space-4);
}

/* 分布标签：三档配色 + 文案，颜色只作辅助（文字已写明级别与月数） */
.dist-item {
  display: inline-flex;
  align-items: center;
  height: 22px;
  padding: 0 var(--space-2);
  font-size: var(--text-caption);
  line-height: 1;
  border-radius: var(--radius-xs);
  white-space: nowrap;
}

.dist-normal {
  color: var(--color-success);
  background-color: var(--color-success-bg);
  border: 1px solid var(--color-success-border);
}

.dist-warn {
  color: var(--color-warning);
  background-color: var(--color-warning-bg);
  border: 1px solid var(--color-warning-border);
}

.dist-danger {
  color: var(--color-danger);
  background-color: var(--color-danger-bg);
  border: 1px solid var(--color-danger-border);
}

.dist-unit {
  font-size: var(--text-caption);
  color: var(--color-neutral-500);
}

.num {
  font-variant-numeric: tabular-nums;
}

.footnote {
  margin: var(--space-4) 0 0;
  font-size: var(--text-caption);
  line-height: var(--lh-caption);
  color: var(--color-neutral-500);
}

@media (prefers-reduced-motion: reduce) {
  .bar { transition: none; }
}
</style>
