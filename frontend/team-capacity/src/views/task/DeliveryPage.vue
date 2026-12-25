<template>
  <div class="page">
    <h2 class="page-title">版本交付</h2>

    <div class="toolbar">
      <div class="filters">
        <el-button size="small" @click="shiftYear(-1)">上一年</el-button>
        <el-select v-model="year" size="small" style="width:120px" @change="load">
          <el-option v-for="item in yearOptions" :key="item" :label="item + ' 年'" :value="item" />
        </el-select>
        <el-button size="small" @click="shiftYear(1)">下一年</el-button>
        <span class="text-muted">缺省当前年</span>
      </div>
      <div class="legend">
        <span><i class="dot dot-ft" />功能测试版</span>
        <span><i class="dot dot-release" />正式版</span>
        <span><i class="dot dot-prod" />投产</span>
      </div>
    </div>

    <!-- 三张汇总卡：数字直接用后端 total，前端不对桶求和 -->
    <div class="stat-row">
      <div class="stat-card">
        <div class="stat-key">功能测试版交付</div>
        <div class="stat-value">
          {{ data ? data.totalFtCount : '—' }}<span class="stat-unit">个</span>
        </div>
      </div>
      <div class="stat-card">
        <div class="stat-key">正式版交付</div>
        <div class="stat-value">
          {{ data ? data.totalReleaseCount : '—' }}<span class="stat-unit">个</span>
        </div>
      </div>
      <div class="stat-card">
        <div class="stat-key">投产</div>
        <div class="stat-value">
          {{ data ? data.totalProdCount : '—' }}<span class="stat-unit">个</span>
        </div>
      </div>
    </div>

    <div v-loading="loading" class="panel">
      <div class="panel-head">
        <h3 class="panel-title">月度工作量</h3>
        <span class="text-muted">单位：人天 · 柱高按当年最高月缩放</span>
      </div>

      <!-- 手写柱状而不是引图表库：12 个月 × 3 系列，div 足够；
           下面的明细表是同一份数据的表格视图，图表只是辅助（无障碍 §12.2） -->
      <div class="chart" role="img" :aria-label="chartAriaLabel">
        <div v-for="bucket in buckets" :key="bucket.month" class="chart-col">
          <div class="chart-bars">
            <div class="bar bar-ft" :style="barStyle(bucket.ftWorkload)" :title="'功能测试版 ' + fmt(bucket.ftWorkload) + ' 人天'" />
            <div class="bar bar-release" :style="barStyle(bucket.releaseWorkload)" :title="'正式版 ' + fmt(bucket.releaseWorkload) + ' 人天'" />
            <div class="bar bar-prod" :style="barStyle(bucket.prodWorkload)" :title="'投产 ' + fmt(bucket.prodWorkload) + ' 人天'" />
          </div>
        </div>
      </div>
      <div class="chart-axis">
        <span v-for="bucket in buckets" :key="bucket.month">{{ monthLabel(bucket.month) }}</span>
      </div>

      <p v-if="data && isEmptyYear" class="chart-empty">
        {{ data.year }} 年没有登记任何里程碑日期，因此三个系列都是 0。
      </p>
    </div>

    <div class="panel panel-gap">
      <div class="panel-head">
        <h3 class="panel-title">月度明细</h3>
        <span class="text-muted">每格一个数字：数量（个） / 工作量（人天）；0 值置灰</span>
      </div>

      <!-- 分组表头：每个里程碑拆成「数量」「工作量」两列，一格只放一个数字，避免「0 个 / 0.0」两指标混在一起 -->
      <el-table
        v-if="data || loading || loadError"
        class="detail-table"
        :data="buckets"
        border
        size="small"
        show-summary
        :summary-method="summaryMethod"
        :row-class-name="rowClassName"
      >
        <template slot="empty">
          <table-empty
            :loading="loading"
            :error="loadError"
            error-title="版本交付加载失败"
            empty-text="该年没有交付记录"
            empty-hint="12 个月都是 0 时也会列出空行；若整张表为空，通常是年份参数异常，请重试。"
            @retry="load"
          />
        </template>
        <el-table-column prop="month" label="月份" width="110">
          <template slot-scope="scope"><span class="num">{{ scope.row.month }}</span></template>
        </el-table-column>
        <el-table-column label="功能测试版" align="center">
          <el-table-column prop="ftCount" label="数量（个）" min-width="96" align="right">
            <template slot-scope="scope">
              <span class="metric-num" :class="{ 'is-zero': !scope.row.ftCount }">{{ scope.row.ftCount || 0 }}</span>
            </template>
          </el-table-column>
          <el-table-column prop="ftWorkload" label="工作量（人天）" min-width="124" align="right">
            <template slot-scope="scope">
              <span class="metric-num" :class="{ 'is-zero': !Number(scope.row.ftWorkload) }">{{ fmt(scope.row.ftWorkload) }}</span>
            </template>
          </el-table-column>
        </el-table-column>
        <el-table-column label="正式版" align="center">
          <el-table-column prop="releaseCount" label="数量（个）" min-width="96" align="right">
            <template slot-scope="scope">
              <span class="metric-num" :class="{ 'is-zero': !scope.row.releaseCount }">{{ scope.row.releaseCount || 0 }}</span>
            </template>
          </el-table-column>
          <el-table-column prop="releaseWorkload" label="工作量（人天）" min-width="124" align="right">
            <template slot-scope="scope">
              <span class="metric-num" :class="{ 'is-zero': !Number(scope.row.releaseWorkload) }">{{ fmt(scope.row.releaseWorkload) }}</span>
            </template>
          </el-table-column>
        </el-table-column>
        <el-table-column label="投产" align="center">
          <el-table-column prop="prodCount" label="数量（个）" min-width="96" align="right">
            <template slot-scope="scope">
              <span class="metric-num" :class="{ 'is-zero': !scope.row.prodCount }">{{ scope.row.prodCount || 0 }}</span>
            </template>
          </el-table-column>
          <el-table-column prop="prodWorkload" label="工作量（人天）" min-width="124" align="right">
            <template slot-scope="scope">
              <span class="metric-num" :class="{ 'is-zero': !Number(scope.row.prodWorkload) }">{{ fmt(scope.row.prodWorkload) }}</span>
            </template>
          </el-table-column>
        </el-table-column>
      </el-table>

      <p v-if="data" class="footnote">
        全年：功能测试版 {{ data.totalFtCount }} 个、正式版 {{ data.totalReleaseCount }} 个、投产 {{ data.totalProdCount }} 个。
        固定 12 行是后端补齐的结果（无数据给 0），本页不做按月份分组，也不补空月。
      </p>
    </div>
  </div>
</template>

<script>
import { getDeliveryStats } from '@/api/taskApi';
import { CODE_SUCCESS } from '@/constants';
import TableEmpty from '@/components/TableEmpty.vue';

/**
 * 版本交付（`/delivery`，P1 · API-22）。
 *
 * <p>页面职责只有三件事：切年份、把 12 个桶画成柱、把桶列成表。
 * 分桶、补零、全年数量汇总全部由后端给（方案 §4.9）：这里一旦自己 groupBy 或改口径，
 * 后端改口径时页面就会与接口各说各话。唯一的例外是合计行的工作量合计——后端未单独返回
 * 全年工作量，这里对 12 个桶按列求和仅作展示，不参与任何阈值判断。</p>
 *
 * <p>月度明细采用分组表头（里程碑 → 数量 / 工作量），一格只展示一个数字；
 * 0 值置灰、全零行整行淡化，有交付的月份在 12 行里一眼可见。</p>
 */
export default {
  name: 'DeliveryPage',
  components: { TableEmpty },
  data() {
    const currentYear = new Date().getFullYear();
    return {
      year: currentYear,
      loading: false,
      loadError: '',
      data: null
    };
  },
  computed: {
    /**
     * 年份下拉：当前年往前 5 年、往后 1 年。
     * 不下拉 1970~2999 全量 —— 后端允许不代表界面上有意义，选个 1980 年只会得到一屏 0。
     * @returns {number[]} 年份列表（升序）
     */
    yearOptions() {
      const currentYear = new Date().getFullYear();
      const options = [];
      for (let offset = -5; offset <= 1; offset++) {
        options.push(currentYear + offset);
      }
      return options;
    },

    /**
     * @returns {Array} 12 个月桶；未加载时给 12 个空桶，保证图表高度不塌陷
     */
    buckets() {
      if (this.data && this.data.buckets) {
        return this.data.buckets;
      }
      const placeholder = [];
      for (let month = 1; month <= 12; month++) {
        placeholder.push({
          month: this.year + '-' + (month < 10 ? '0' + month : month),
          ftCount: 0,
          ftWorkload: 0,
          releaseCount: 0,
          releaseWorkload: 0,
          prodCount: 0,
          prodWorkload: 0
        });
      }
      return placeholder;
    },

    /**
     * 柱高基准：三个系列里的最大月工作量，至少为 1（避免除零）。
     * @returns {number} 基准值
     */
    maxWorkload() {
      let max = 0;
      this.buckets.forEach(bucket => {
        max = Math.max(max, Number(bucket.ftWorkload) || 0,
          Number(bucket.releaseWorkload) || 0, Number(bucket.prodWorkload) || 0);
      });
      return Math.max(max, 1);
    },

    /**
     * 全年是否一个里程碑都没有。
     * @returns {boolean} 是否空年
     */
    isEmptyYear() {
      const d = this.data;
      return !!d && !d.totalFtCount && !d.totalReleaseCount && !d.totalProdCount;
    },

    /**
     * 图表的文字替代：读屏用户听这一句，细节去下面的表格看。
     * @returns {string} aria-label
     */
    chartAriaLabel() {
      const d = this.data;
      if (!d) {
        return '月度交付图表加载中';
      }
      return d.year + ' 年交付：功能测试版 ' + d.totalFtCount + ' 个，正式版 ' +
        d.totalReleaseCount + ' 个，投产 ' + d.totalProdCount + ' 个';
    }
  },
  created() {
    this.load();
  },
  methods: {
    load() {
      this.loading = true;
      this.loadError = '';
      getDeliveryStats({ year: this.year })
        .then(res => {
          if (res.code === CODE_SUCCESS) {
            this.data = res.data;
            return;
          }
          // 失败时清空：留着上一年的数据配上新的年份，比空着更误导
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
     * 切换年份：越界时不发请求，直接提示。
     * @param {number} delta 年增量
     */
    shiftYear(delta) {
      const next = this.year + delta;
      if (next < 1970 || next > 2999) {
        this.$message.warning('年份超出可查询范围');
        return;
      }
      this.year = next;
      this.load();
    },

    /**
     * 柱高：非零值至少 2px，否则「有 0.5 人天」和「0」在视觉上没区别。
     * @param {number|string} workload 工作量
     * @returns {Object} style
     */
    barStyle(workload) {
      const value = Number(workload) || 0;
      if (value <= 0) {
        return { height: '0' };
      }
      const percent = Math.min((value / this.maxWorkload) * 100, 100);
      return { height: 'max(' + percent.toFixed(2) + '%, 2px)' };
    },

    /**
     * @param {string} month yyyy-MM
     * @returns {string} 如 12月
     */
    monthLabel(month) {
      const parts = String(month).split('-');
      return parts.length === 2 ? Number(parts[1]) + '月' : month;
    },

    /**
     * 合计行：数量取后端 total*Count（口径单一来源），工作量按列对 12 个桶求和（纯展示汇总）。
     * 列顺序：月份、功能测试版-数量、功能测试版-工作量、正式版-数量、正式版-工作量、投产-数量、投产-工作量。
     * @param {Object} param 含 columns 的 el-table summary 入参
     * @returns {Array<string|number>} 与列一一对应的合计文本
     */
    summaryMethod({ columns }) {
      const d = this.data || {};
      const sum = key => this.buckets.reduce((acc, bucket) => acc + (Number(bucket[key]) || 0), 0);
      return columns.map((column, index) => {
        if (index === 0) {
          return '合计';
        }
        switch (column.property) {
          case 'ftCount':
            return d.totalFtCount || 0;
          case 'ftWorkload':
            return this.fmt(sum('ftWorkload'));
          case 'releaseCount':
            return d.totalReleaseCount || 0;
          case 'releaseWorkload':
            return this.fmt(sum('releaseWorkload'));
          case 'prodCount':
            return d.totalProdCount || 0;
          case 'prodWorkload':
            return this.fmt(sum('prodWorkload'));
          default:
            return '';
        }
      });
    },

    /**
     * 整月三个里程碑都为 0 的行加淡色类，让有交付的月份在 12 行里一眼跳出来。
     * @param {Object} param 含 row 的 el-table 入参
     * @returns {string} 行类名
     */
    rowClassName({ row }) {
      const empty = !row.ftCount && !Number(row.ftWorkload) &&
        !row.releaseCount && !Number(row.releaseWorkload) &&
        !row.prodCount && !Number(row.prodWorkload);
      return empty ? 'row-empty' : '';
    },

    /**
     * @param {number|string} value 工作量
     * @returns {string} 1 位小数
     */
    fmt(value) {
      return Number(value || 0).toFixed(1);
    }
  }
};
</script>

<style scoped>
.toolbar {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: var(--space-3);
  margin-bottom: var(--space-4);
}

.filters {
  display: flex;
  align-items: center;
  gap: var(--space-2);
}

/* 图例：色块 + 文字，颜色不单独承载语义 */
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

.dot-ft { background-color: var(--color-primary-500); }
.dot-release { background-color: var(--color-info); }
.dot-prod { background-color: var(--color-success); }

.stat-row {
  display: flex;
  gap: var(--space-4);
  margin-bottom: var(--space-4);
}

.stat-card {
  flex: 1 1 0;
  min-width: 0;
  padding: var(--space-4) var(--space-5);
  background-color: var(--color-neutral-0);
  border: 1px solid var(--color-neutral-200);
  border-radius: var(--radius-lg);
}

.stat-key {
  font-size: var(--text-caption);
  line-height: var(--lh-caption);
  color: var(--color-neutral-500);
}

.stat-value {
  margin-top: var(--space-1);
  font-size: var(--text-h2);
  line-height: var(--lh-h2);
  font-weight: 600;
  color: var(--color-neutral-900);
  font-variant-numeric: tabular-nums;
}

.stat-unit {
  margin-left: var(--space-1);
  font-size: var(--text-caption);
  font-weight: 400;
  color: var(--color-neutral-500);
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

/* 图表区固定 200px：数据到达前后高度一致，避免加载完成时页面跳动 */
.chart {
  display: flex;
  align-items: flex-end;
  gap: var(--space-3);
  height: 200px;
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
  gap: 3px;
  width: 100%;
  height: 100%;
  justify-content: center;
}

.bar {
  width: 9px;
  border-radius: var(--radius-xs) var(--radius-xs) 0 0;
  transition: height 0.2s ease;
}

.bar-ft { background-color: var(--color-primary-500); }
.bar-release { background-color: var(--color-info); }
.bar-prod { background-color: var(--color-success); }

.chart-axis {
  display: flex;
  gap: var(--space-3);
  padding: var(--space-2) var(--space-2) 0;
}

.chart-axis span {
  flex: 1 1 0;
  min-width: 0;
  text-align: center;
  font-size: var(--text-caption);
  color: var(--color-neutral-500);
  font-variant-numeric: tabular-nums;
}

.chart-empty {
  margin: var(--space-4) 0 0;
  font-size: var(--text-sm);
  line-height: var(--lh-sm);
  color: var(--color-neutral-500);
}

.num {
  font-variant-numeric: tabular-nums;
}

/* ---------- 月度明细：分组列、一格一个数字 ---------- */
.metric-num {
  font-variant-numeric: tabular-nums;
  color: var(--color-neutral-900);
}

/* 0 值置灰：12 个月里有交付的月份只占少数，弱化 0 之后一眼能找到有数的格子 */
.metric-num.is-zero {
  color: var(--color-neutral-400);
}

/* el-table 渲染在子组件内部，scoped 必须用 >>> 穿透（vue-loader 13 只认它）
   全零的月份整行变淡，进一步把有交付的月份凸显出来 */
.detail-table >>> .el-table__body tr.row-empty > td.el-table__cell {
  color: var(--color-neutral-400);
}

/* 合计行：与表头同底色 + 加粗，和 12 个月的数据行区分开 */
.detail-table >>> .el-table__footer-wrapper td.el-table__cell {
  background-color: var(--color-neutral-50);
  font-weight: 600;
  color: var(--color-neutral-900);
}

.detail-table >>> .el-table__footer-wrapper td.el-table__cell .cell {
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
