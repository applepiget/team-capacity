<template>
  <div class="page">
    <h2 class="page-title">产能管理</h2>

    <!-- 本月 / 本季度产能预览：不用切换区间就能先看到两个完整周期的负荷，点击卡片切换下方明细 -->
    <section class="preview-section">
      <div class="preview-head">
        <h3 class="preview-head-title">产能预览</h3>
        <span class="preview-head-hint">点击卡片可切换查看对应区间明细</span>
      </div>
      <div class="preview-grid">
        <div
          v-for="card in previewCards"
          :key="card.key"
          class="preview-card"
          :class="{ 'is-active': activePreset === card.preset }"
          role="button"
          tabindex="0"
          :aria-label="'查看' + card.title"
          @click="selectPreset(card.preset)"
          @keydown.enter.prevent="selectPreset(card.preset)"
          @keydown.space.prevent="selectPreset(card.preset)"
        >
          <div class="preview-card-head">
            <div class="preview-card-titles">
              <span class="preview-title">{{ card.title }}</span>
              <span class="preview-range">{{ card.rangeText }}</span>
            </div>
            <span v-if="card.data" class="preview-badge" :class="'badge-' + card.levelKey">
              <app-icon :name="card.alertMeta.icon" :size="14" />
              {{ card.alertMeta.label }}
            </span>
          </div>

          <div v-if="card.data" class="preview-metrics">
            <div class="preview-metric">
              <span class="preview-metric-label" title="按开发工作量（功能 + 非功能 + 管控）核算">已排期工作量</span>
              <span class="preview-metric-value">
                {{ fmt(card.data.workload) }}<em class="unit">人天</em>
              </span>
            </div>
            <div class="preview-metric">
              <span class="preview-metric-label">理论产能</span>
              <span class="preview-metric-value">
                {{ fmt(card.data.capacity) }}<em class="unit">人天</em>
              </span>
            </div>
            <div class="preview-metric">
              <span class="preview-metric-label" title="正数为超载，负数为空闲">产能差额</span>
              <span class="preview-metric-value" :class="'value-' + card.levelKey">
                <template v-if="isIdleGap(card.data.gap)">空闲 {{ fmt(Math.abs(number(card.data.gap))) }}<em class="unit">人天</em></template>
                <template v-else-if="isOverGap(card.data.gap)">超载 {{ fmt(number(card.data.gap)) }}<em class="unit">人天</em></template>
                <template v-else>{{ signed(card.data.gap) }}<em class="unit">人天</em></template>
              </span>
            </div>
            <div class="preview-metric">
              <span class="preview-metric-label">差额率</span>
              <span class="preview-metric-value" :class="'value-' + card.levelKey">
                {{ fmtRatio(card.data.gapRatio) }}
              </span>
            </div>
          </div>
          <p v-else-if="card.loading" class="preview-placeholder">核算中…</p>
          <p v-else class="preview-placeholder preview-error">
            {{ card.error || '预览加载失败' }}
            <span
              class="preview-retry"
              role="button"
              tabindex="0"
              @click.stop="loadPreviews"
              @keydown.enter.stop.prevent="loadPreviews"
            >重试</span>
          </p>
        </div>
      </div>
    </section>

    <capacity-range-bar
      :value="range"
      :active-preset="activePreset"
      :presets="presets"
      :loading="loading"
      :meta="loadedAt ? '核算于 ' + loadedAt : ''"
      @change="handleRangeChange"
      @refresh="refreshAll"
    />

    <!-- 首次加载：四卡骨架，形状与真实卡片一致，数据到达不跳高度 -->
    <div v-if="loading && !summary" class="stat-row">
      <div v-for="n in 4" :key="n" class="stat-item stat-skeleton">
        <span class="skeleton-icon" />
        <div class="stat-body">
          <span class="skeleton-value" />
          <span class="skeleton-label" />
        </div>
      </div>
    </div>

    <template v-else>
      <!-- 数字卡 ×4：五个值全部取接口返回，前端只做格式化（方案 §6.5） -->
      <div v-if="summary" class="stat-row">
        <div v-for="card in cards" :key="card.key" class="stat-item">
          <span class="stat-icon" :class="card.tone === 'plain' ? 'icon-plain' : 'icon-' + card.tone">
            <app-icon :name="card.icon" :size="20" />
          </span>
          <div class="stat-body">
            <div class="stat-value" :class="card.tone === 'plain' ? '' : 'value-' + card.tone">
              <span v-if="card.prefix" class="stat-prefix">{{ card.prefix }}</span>{{ card.value }}<span v-if="card.unit" class="stat-unit">{{ card.unit }}</span>
            </div>
            <div class="stat-label" :title="card.hint || ''">{{ card.label }}</div>
          </div>
        </div>
      </div>

      <!-- 预警条：颜色 + 图标 + 文案三重表达，不只靠颜色（ui.md §1.4） -->
      <div v-if="summary" class="alert-bar" :class="'alert-' + levelKey">
        <app-icon :name="alertMeta.icon" :size="16" class="alert-icon" />
        <div class="alert-body">
          <strong>{{ alertTitle }}</strong>
          <span class="alert-desc">{{ alertDesc }}</span>
        </div>
      </div>

      <div class="panel">
        <div class="panel-head">
          <div class="panel-head-main">
            <h3 class="panel-title">已排期 vs 理论产能</h3>
            <!-- 口径标识：直接用「从今天起算 / 完整自然周期」说明，不用抽象分类词 -->
            <span class="scope-chip" :class="'scope-' + scopeMeta.key">{{ scopeMeta.label }}</span>
          </div>
          <span class="text-muted">{{ rangeText }}</span>
        </div>

        <capacity-compare-bar
          v-if="summary"
          :workload="number(summary.workload)"
          :capacity="number(summary.capacity)"
        />

        <el-table
          v-if="summary || loading || loadError"
          :data="summary ? summary.breakdown : []"
          border
          size="small"
        >
          <template slot="empty">
            <table-empty
              :loading="loading"
              :error="loadError"
              error-title="产能核算失败"
              empty-text="该区间没有已排期任务"
              empty-hint="明细为空表示这段时间没有任何计入状态的任务，因此已排期为 0；可切换区间再确认。"
              @retry="load"
            />
          </template>
          <el-table-column label="任务编号" width="160">
            <template slot-scope="scope">
              <span class="mono">{{ scope.row.taskNo || '—' }}</span>
            </template>
          </el-table-column>
          <el-table-column label="任务名称" min-width="200" show-overflow-tooltip>
            <template slot-scope="scope">{{ scope.row.taskName }}</template>
          </el-table-column>
          <el-table-column label="状态" width="120">
            <template slot-scope="scope">
              <el-tag :type="statusTag(scope.row.status)" size="small">{{ scope.row.statusDesc }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column label="开发工作量" width="110">
            <template slot-scope="scope">{{ fmt(scope.row.workload) }}</template>
          </el-table-column>
          <el-table-column label="计划区间" width="200">
            <template slot-scope="scope">{{ scope.row.planStartDate }} ~ {{ scope.row.planEndDate }}</template>
          </el-table-column>
          <!-- 归属口径：按投产日期整笔计入所在区间，不再按计划重叠天数摊分 -->
          <el-table-column label="投产时间" width="110">
            <template slot-scope="scope">{{ scope.row.prodDate || '—' }}</template>
          </el-table-column>
          <el-table-column label="归属人天" width="110" align="right">
            <template slot-scope="scope">
              <strong class="num">{{ fmt(scope.row.allocated) }}</strong>
            </template>
          </el-table-column>
        </el-table>

        <!--
          合计行取接口的 workload，而不是前端把明细加一遍：
          前端再算一次就多出一份「真相」（方案 §6.5）。想让系统管理员核对时，
          鼠标悬停能看到「逐行相加应等于此值」—— 不一致就是后端 AC-10 失效，
          而不是两个数各自算错。
        -->
        <div v-if="summary && summary.breakdown.length" class="table-footer">
          <span class="footer-hint" title="明细逐行相加应严格等于此值（AC-10）">合计（已排期工作量）</span>
          <span class="num footer-value">{{ fmt(summary.workload) }} 人天</span>
        </div>

        <p v-if="summary" class="footnote">{{ footnote }}</p>
        <p v-if="summary && summary.gapRatio === null" class="footnote footnote-warn">
          该区间没有计产能人员（或没有工作日），产能为 0，差额率无法计算，因此显示「—」而不是 0%。
        </p>
      </div>
    </template>
  </div>
</template>

<script>
import { getCapacitySummary } from '@/api/capacityApi';
import {
  ALERT_LEVEL_MAP,
  CODE_SUCCESS,
  CAPACITY_DEFAULT_PRESET,
  CAPACITY_FORWARD_PRESET
} from '@/constants';
import { TASK_STATUS_OPTIONS, statusTag } from '@/constants/task';
import { formatDate, resolveRange } from './range';
import { fmtDecimal, fmtGap, fmtRatio, levelClass } from './format';
import CapacityRangeBar from './CapacityRangeBar.vue';
import CapacityCompareBar from './CapacityCompareBar.vue';
import TableEmpty from '@/components/TableEmpty.vue';

/**
 * 产能总览（`/capacity`，P0）。
 *
 * <p>整页只有一个刷新入口 {@link #load}：快捷区间、日期选择、重算按钮都汇到它，
 * 所以「点了本周却显示上月」这类状态错位不可能发生。</p>
 */
export default {
  name: 'CapacityPage',
  components: {
    CapacityRangeBar,
    CapacityCompareBar,
    TableEmpty
  },
  data() {
    // 默认「未来 3 个月」：产能管理更关注未来一段时间的可用产能，而非本月已过去的部分
    const initial = resolveRange(CAPACITY_DEFAULT_PRESET);
    return {
      // 前瞻视角快捷项（不含本月 / 本季度完整周期，那两个由上方预览卡承担）
      presets: CAPACITY_FORWARD_PRESET,
      // 默认未来 3 个月：月/季末查看下季度时不会只剩 1 天
      range: [initial.startDate, initial.endDate],
      activePreset: CAPACITY_DEFAULT_PRESET,
      loading: false,
      loadError: '',
      summary: null,
      loadedAt: '',
      // 本月 / 本季度完整周期产能预览（独立于当前选中区间，互不影响）
      previews: {
        month: { loading: false, error: '', data: null },
        quarter: { loading: false, error: '', data: null }
      }
    };
  },
  computed: {
    /**
     * 两张预览卡：本月、本季度完整自然周期。数据字段直接取接口返回，前端只做展示格式化。
     * @returns {Array} 卡片定义
     */
    previewCards() {
      return [
        this.buildPreviewCard('month', 'thisMonth', '本月产能'),
        this.buildPreviewCard('quarter', 'thisQuarter', '本季度产能')
      ];
    },

    /**
     * 当前区间的口径说明（用大白话，不用「滚动 / 日历」这类抽象分类）：
     * fromToday → 从今天起算；fullPeriod → 完整自然周期；未选快捷项 → 自定义区间。
     * @returns {{ key: string, label: string, name: string }}
     */
    scopeMeta() {
      const preset = this.presets.filter(item => item.value === this.activePreset)[0];
      if (!preset) {
        // 点击上方预览卡切到「本月 / 本季度」完整周期时，快捷项不在列表里，按完整自然周期标识
        const fullPeriodNames = { thisMonth: '本月', thisQuarter: '本季度' };
        if (fullPeriodNames[this.activePreset]) {
          return { key: 'full-period', label: '完整自然周期', name: fullPeriodNames[this.activePreset] };
        }
        return { key: 'custom', label: '自定义区间', name: '' };
      }
      const fromToday = preset.group === 'fromToday';
      return {
        key: fromToday ? 'from-today' : 'full-period',
        label: fromToday ? '从今天起算' : '完整自然周期',
        name: preset.label
      };
    },

    /**
     * 当前预警级别的视觉配置。summary 未到时不渲染预警条。
     * @returns {Object} ALERT_LEVEL_MAP 的一项
     */
    alertMeta() {
      const level = this.summary ? this.summary.alertLevel : 0;
      return ALERT_LEVEL_MAP[level] || ALERT_LEVEL_MAP[1];
    },

    /**
     * 级别码 → 用于 class 后缀的语义名（不在这里判断阈值，阈值在后端）。
     * @returns {string} normal / warn / danger
     */
    levelKey() {
      const level = this.summary ? this.summary.alertLevel : 1;
      if (level === 3) return 'danger';
      if (level === 2) return 'warn';
      return 'normal';
    },

    alertTitle() {
      if (!this.summary) return '';
      if (this.summary.alertLevel === 1) {
        return '正常：已排期未超出理论产能';
      }
      return this.alertMeta.label + '：已排期超出理论产能 ' + this.fmt(this.summary.gapRatio) + '%';
    },

    alertDesc() {
      if (!this.summary) return '';
      const gap = this.number(this.summary.gap);
      if (gap > 0) {
        return '超出 ' + this.fmt(Math.abs(gap)) + ' 人天（已排期 ' + this.fmt(this.summary.workload) +
          '，产能 ' + this.fmt(this.summary.capacity) + '）。';
      }
      return '富余 ' + this.fmt(Math.abs(gap)) + ' 人天（已排期 ' + this.fmt(this.summary.workload) +
        '，产能 ' + this.fmt(this.summary.capacity) + '）。';
    },

    /**
     * 四张数字卡的显示值。gap 带符号，gapRatio 为 null 显示「—」。
     * @returns {Array} 卡片定义
     */
    cards() {
      const s = this.summary || {};
      return [
        {
          key: 'workload',
          icon: 'task',
          tone: 'plain',
          label: '已排期工作量',
          hint: '按开发工作量（功能 + 非功能 + 管控）核算',
          value: this.fmt(s.workload),
          unit: '人天'
        },
        {
          key: 'capacity',
          icon: 'people',
          tone: 'plain',
          label: '理论产能',
          value: this.fmt(s.capacity),
          unit: '人天'
        },
        {
          key: 'gap',
          icon: 'exchange',
          tone: this.levelKey,
          label: '产能差额',
          // 差额按语义文字展示：负数「空闲 X 人天」、正数「超载 X 人天」、零「0.0 人天」；
          // 前缀与主数字同字号，不显示正负号
          prefix: this.isIdleGap(s.gap) ? '空闲' : (this.isOverGap(s.gap) ? '超载' : ''),
          value: this.isIdleGap(s.gap) || this.isOverGap(s.gap)
            ? this.fmt(Math.abs(this.number(s.gap)))
            : this.signed(s.gap),
          unit: '人天'
        },
        {
          key: 'gapRatio',
          icon: 'alert',
          tone: this.levelKey,
          label: '差额率',
          value: s.gapRatio === null || s.gapRatio === undefined ? '—' : this.fmt(s.gapRatio) + '%'
        }
      ];
    },

    rangeText() {
      const s = this.summary;
      if (!s) return '';
      // 带口径与快捷项名称（含月份），如「未来 3 个月（12–2月） · 2026-12-17 ~ 2027-02-28，共 74 个自然日 / 10 个工作日」
      const prefix = this.scopeMeta.name ? this.scopeMeta.name + ' · ' : '';
      return prefix + s.startDate + ' ~ ' + s.endDate + '，共 ' +
        s.dayCount + ' 个自然日 / ' + s.workdayCount + ' 个工作日';
    },

    /**
     * 口径脚注：让系统管理员看到 132.0 时能自己复核「5 人 × 22 天 × 1.20」。
     * includedStatus 由后端回传，不在前端猜「已投产算没算」。
     * @returns {string} 脚注文本
     */
    footnote() {
      const s = this.summary;
      if (!s) return '';
      const statuses = (s.includedStatus || []).map(this.statusLabel).join('、');
      const online = s.onlineExcluded === 0 ? '（已投产任务计入）' : '（已投产任务已移出）';
      return '核算口径：饱和度系数 ' + Number(s.saturationFactor).toFixed(2) +
        ' · 计产能 ' + s.capacityPersonCount + ' 人 · 区间工作日 ' + s.workdayCount + ' 天' +
        ' · 计入状态：' + statuses + online +
        '。理论产能 = ' + s.capacityPersonCount + ' × ' + s.workdayCount + ' × ' +
        Number(s.saturationFactor).toFixed(2) + ' = ' + this.fmt(s.capacity) + ' 人天。' +
        '开发工作量按投产日期整笔计入所在区间（不跨月摊分）。';
    }
  },
  created() {
    this.load();
    this.loadPreviews();
  },
  methods: {
    /**
     * 组装一张预览卡：包含周期文案、预警级别、接口数据与加载/错误状态。
     * @param {string} key previews 中的键：month / quarter
     * @param {string} preset 对应快捷项：thisMonth / thisQuarter
     * @param {string} title 卡片标题
     * @returns {Object} 卡片定义
     */
    buildPreviewCard(key, preset, title) {
      const state = this.previews[key] || {};
      const level = state.data ? state.data.alertLevel : 1;
      return {
        key,
        preset,
        title,
        rangeText: this.periodSubtitle(preset),
        loading: !!state.loading,
        error: state.error || '',
        data: state.data || null,
        levelKey: levelClass(level),
        alertMeta: ALERT_LEVEL_MAP[level] || ALERT_LEVEL_MAP[1]
      };
    },

    /**
     * 预览卡的周期副标题：如「2026年12月 · 12/01 ~ 12/31」「2026年 Q4 · 10/01 ~ 12/31」。
     * @param {string} preset thisMonth / thisQuarter
     * @returns {string} 周期说明
     */
    periodSubtitle(preset) {
      const range = resolveRange(preset);
      const year = range.startDate.slice(0, 4);
      const startMonth = Number(range.startDate.slice(5, 7));
      const span = range.startDate.slice(5, 7) + '/' + range.startDate.slice(8, 10) +
        ' ~ ' + range.endDate.slice(5, 7) + '/' + range.endDate.slice(8, 10);
      if (preset === 'thisMonth') {
        return year + '年' + startMonth + '月 · ' + span;
      }
      return year + '年 Q' + (Math.floor((startMonth - 1) / 3) + 1) + ' · ' + span;
    },

    /**
     * 加载本月与本季度两张预览卡（两次独立请求，互不影响；失败可单独重试）。
     */
    loadPreviews() {
      [['month', 'thisMonth'], ['quarter', 'thisQuarter']].forEach(pair => {
        const state = this.previews[pair[0]];
        const range = resolveRange(pair[1]);
        state.loading = true;
        state.error = '';
        getCapacitySummary({ startDate: range.startDate, endDate: range.endDate })
          .then(res => {
            if (res.code === CODE_SUCCESS) {
              state.data = res.data;
              return;
            }
            state.data = null;
            state.error = res.msg || '预览加载失败';
          })
          .catch(() => {
            state.data = null;
            state.error = '网络异常，预览加载失败';
          })
          .then(() => {
            state.loading = false;
          });
      });
    },

    /**
     * 点击预览卡：把当前区间切到「本月」或「本季度」完整周期并刷新明细。
     * @param {string} preset thisMonth / thisQuarter
     */
    selectPreset(preset) {
      const range = resolveRange(preset);
      this.handleRangeChange({ preset, range: [range.startDate, range.endDate] });
    },

    /**
     * 重算：主明细与两张预览一起刷新，避免预览停留在旧数字。
     */
    refreshAll() {
      this.load();
      this.loadPreviews();
    },

    /**
     * 唯一的刷新入口。
     */
    load() {
      this.loading = true;
      this.loadError = '';
      getCapacitySummary({
        startDate: this.range[0],
        endDate: this.range[1]
      })
        .then(res => {
          if (res.code === CODE_SUCCESS) {
            this.summary = res.data;
            this.loadedAt = this.nowText();
            return;
          }
          // 失败清空数据：留着上一区间的数字比空着更危险（会被当成新区间的结论）
          this.summary = null;
          this.loadError = res.msg || '服务返回异常，请稍后重试';
        })
        .catch(() => {
          this.summary = null;
          this.loadError = '网络异常，请检查后端服务是否已启动';
        })
        .then(() => {
          this.loading = false;
        });
    },

    /**
     * 区间变更：先记住区间，再刷新。
     * @param {Object} payload { preset, range }
     */
    handleRangeChange(payload) {
      this.activePreset = payload.preset;
      this.range = payload.range;
      this.load();
    },

    /**
     * 数值化（可能为 null 或字符串）。
     * @param {*} value 原始值
     * @returns {number} 数字
     */
    number(value) {
      const n = Number(value);
      return isNaN(n) ? 0 : n;
    },

    /**
     * 固定 1 位小数（只格式化，不重算口径）。实现集中在 format.js，三页共用。
     * @param {*} value 原始值
     * @returns {string} 如 150.3
     */
    fmt(value) {
      return fmtDecimal(value);
    },

    /**
     * 差额率文本（模板预览卡用，委托 format.js 统一格式，null 显示 — 而不是 0%）。
     * @param {*} value 百分数
     * @returns {string} 如 13.9% / —
     */
    fmtRatio(value) {
      return fmtRatio(value);
    },

    /**
     * 产能差额带符号：正数显式加「+」，让「超载」与「富余」一眼可分。
     * @param {*} value 产能差额
     * @returns {string} 如 +18.3 / −14.7 / 0.0
     */
    signed(value) {
      return fmtGap(value);
    },

    /**
     * 产能差额是否为负（负值代表空闲产能，统计卡展示为「空闲 X 人天」而非「−X 人天」）。
     * @param {*} value 产能差额
     * @returns {boolean}
     */
    isIdleGap(value) {
      return this.number(value) < 0;
    },

    /**
     * 产能差额是否为正（正值代表超载，统计卡/预览卡展示为「超载 X 人天」而非「+X 人天」）。
     * @param {*} value 产能差额
     * @returns {boolean}
     */
    isOverGap(value) {
      return this.number(value) > 0;
    },

    /**
     * 状态码 → 标签配色（模板中 <el-tag :type="statusTag(...)"> 调用，必须挂到实例上）。
     * 与任务列表、里程碑页共用 constants/task.js 的同一实现，保证状态配色全站一致。
     * @param {number} status 状态码
     * @returns {string} el-tag type
     */
    statusTag,

    /**
     * 状态码 → 文案（脚注用，未知码原样返回码值，不显示空白）。
     * @param {number} code 状态码
     * @returns {string} 文案
     */
    statusLabel(code) {
      const matched = TASK_STATUS_OPTIONS.filter(item => item.value === code)[0];
      return matched ? matched.label : String(code);
    },

    /**
     * @returns {string} HH:mm
     */
    nowText() {
      const now = new Date();
      return formatDate(now) + ' ' +
        (now.getHours() < 10 ? '0' + now.getHours() : now.getHours()) + ':' +
        (now.getMinutes() < 10 ? '0' + now.getMinutes() : now.getMinutes());
    }
  }
};
</script>

<style scoped>
/* ---------- 数字卡：四卡等分，左右边界与下方面板对齐（沿用 M-01 的卡片规范） ---------- */
.stat-row {
  display: flex;
  gap: var(--space-4);
  margin: var(--space-4) 0 var(--space-4);
}

.stat-item {
  display: flex;
  flex: 1 1 0;
  align-items: center;
  gap: var(--space-4);
  min-width: 0;
  padding: var(--space-5) var(--space-6);
  background-color: var(--color-neutral-0);
  border: 1px solid var(--color-neutral-200);
  border-radius: var(--radius-lg);
}

.stat-icon {
  display: inline-flex;
  flex: 0 0 auto;
  align-items: center;
  justify-content: center;
  width: 40px;
  height: 40px;
  border-radius: var(--radius-md);
}

/* 非语义卡用浅主色；语义卡按级别取语义色底（颜色与文字成对，不单独用底色表达） */
.icon-plain {
  color: var(--color-primary-600);
  background-color: var(--color-primary-50);
}

.icon-normal {
  color: var(--color-success);
  background-color: var(--color-success-bg);
}

.icon-warn {
  color: var(--color-warning);
  background-color: var(--color-warning-bg);
}

.icon-danger {
  color: var(--color-danger);
  background-color: var(--color-danger-bg);
}

.stat-body {
  min-width: 0;
}

.stat-value {
  font-size: var(--text-h2);
  line-height: var(--lh-h2);
  font-weight: 600;
  color: var(--color-primary-600);
  font-variant-numeric: tabular-nums;
}

.value-normal { color: var(--color-success); }
.value-warn { color: var(--color-warning); }
.value-danger { color: var(--color-danger); }

.stat-label {
  margin-top: var(--space-1);
  font-size: var(--text-sm);
  line-height: var(--lh-sm);
  color: var(--color-neutral-500);
}

/* 「空闲」前缀与主数字同字号；人天单位比主数字小一号，保证「空闲 428.4 人天」单行显示 */
.stat-prefix {
  margin-right: var(--space-1);
  font-size: var(--text-h2);
  line-height: var(--lh-h2);
  font-weight: 600;
}

.stat-unit {
  margin-left: var(--space-1);
  font-size: var(--text-h4);
  line-height: var(--lh-h4);
  font-weight: 400;
}

/* 骨架 */
.stat-skeleton {
  align-items: flex-start;
}

.skeleton-icon,
.skeleton-value,
.skeleton-label {
  display: block;
  background-color: var(--color-neutral-100);
  border-radius: var(--radius-sm);
}

.skeleton-icon {
  width: 40px;
  height: 40px;
  border-radius: var(--radius-md);
}

.skeleton-value {
  width: 96px;
  height: 24px;
}

.skeleton-label {
  width: 120px;
  height: 14px;
  margin-top: var(--space-2);
}

/* ---------- 产能预览（本月 / 本季度完整周期） ---------- */
.preview-section {
  margin: var(--space-4) 0;
}

.preview-head {
  display: flex;
  flex-wrap: wrap;
  align-items: baseline;
  justify-content: space-between;
  gap: var(--space-3);
  margin-bottom: var(--space-3);
}

.preview-head-title {
  margin: 0;
  font-size: var(--text-h4);
  line-height: var(--lh-h4);
  font-weight: 600;
  color: var(--color-neutral-900);
}

.preview-head-hint {
  font-size: var(--text-caption);
  line-height: var(--lh-caption);
  color: var(--color-neutral-500);
}

.preview-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: var(--space-4);
}

.preview-card {
  padding: var(--space-4) var(--space-5);
  background-color: var(--color-neutral-0);
  border: 1px solid var(--color-neutral-200);
  border-radius: var(--radius-lg);
  box-shadow: var(--shadow-sm);
  cursor: pointer;
}

.preview-card:hover {
  border-color: var(--color-primary-300);
}

.preview-card:focus-visible {
  outline: none;
  box-shadow: var(--shadow-focus);
}

.preview-card:active {
  background-color: var(--color-neutral-25);
}

.preview-card.is-active {
  border-color: var(--color-primary-400);
}

.preview-card-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: var(--space-3);
}

.preview-card-titles {
  display: flex;
  flex-direction: column;
  gap: var(--space-1);
  min-width: 0;
}

.preview-title {
  font-size: var(--text-body);
  line-height: var(--lh-body);
  font-weight: 600;
  color: var(--color-neutral-900);
}

.preview-range {
  font-size: var(--text-caption);
  line-height: var(--lh-caption);
  color: var(--color-neutral-500);
  font-variant-numeric: tabular-nums;
}

.preview-badge {
  display: inline-flex;
  align-items: center;
  gap: var(--space-1);
  padding: 0 var(--space-2);
  font-size: var(--text-caption);
  line-height: var(--lh-caption);
  border: 1px solid transparent;
  border-radius: var(--radius-full);
  white-space: nowrap;
}

.badge-normal {
  color: var(--color-success);
  background-color: var(--color-success-bg);
  border-color: var(--color-success-border);
}

.badge-warn {
  color: var(--color-warning);
  background-color: var(--color-warning-bg);
  border-color: var(--color-warning-border);
}

.badge-danger {
  color: var(--color-danger);
  background-color: var(--color-danger-bg);
  border-color: var(--color-danger-border);
}

.preview-metrics {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: var(--space-3);
  margin-top: var(--space-4);
}

.preview-metric {
  display: flex;
  flex-direction: column;
  gap: var(--space-1);
  min-width: 0;
}

.preview-metric-label {
  font-size: var(--text-caption);
  line-height: var(--lh-caption);
  color: var(--color-neutral-500);
  white-space: nowrap;
}

.preview-metric-value {
  font-size: var(--text-h4);
  line-height: var(--lh-h4);
  font-weight: 600;
  color: var(--color-neutral-900);
  font-variant-numeric: tabular-nums;
}

.preview-metric-value.value-normal {
  color: var(--color-success);
}

.preview-metric-value.value-warn {
  color: var(--color-warning);
}

.preview-metric-value.value-danger {
  color: var(--color-danger);
}

.preview-metric-value .unit {
  margin-left: var(--space-1);
  font-size: var(--text-caption);
  font-weight: 400;
  font-style: normal;
  color: var(--color-neutral-500);
}

.preview-placeholder {
  margin: var(--space-4) 0 0;
  font-size: var(--text-sm);
  line-height: var(--lh-sm);
  color: var(--color-neutral-500);
}

.preview-retry {
  margin-left: var(--space-2);
  color: var(--color-primary-600);
  cursor: pointer;
}

.preview-retry:hover {
  color: var(--color-primary-700);
}

/* ---------- 预警条 ---------- */
.alert-bar {
  display: flex;
  align-items: flex-start;
  gap: var(--space-3);
  margin-bottom: var(--space-4);
  padding: var(--space-3) var(--space-4);
  border: 1px solid transparent;
  border-radius: var(--radius-md);
}

.alert-normal {
  color: var(--color-success);
  background-color: var(--color-success-bg);
  border-color: var(--color-success-border);
}

.alert-warn {
  color: var(--color-warning);
  background-color: var(--color-warning-bg);
  border-color: var(--color-warning-border);
}

.alert-danger {
  color: var(--color-danger);
  background-color: var(--color-danger-bg);
  border-color: var(--color-danger-border);
}

.alert-icon {
  flex: 0 0 auto;
  margin-top: 3px;
}

.alert-body {
  min-width: 0;
  font-size: var(--text-body);
  line-height: var(--lh-body);
}

.alert-body strong {
  font-weight: 600;
}

.alert-desc {
  margin-left: var(--space-2);
  color: var(--color-neutral-700);
}

/* ---------- 面板 ---------- */
.panel-head {
  display: flex;
  flex-wrap: wrap;
  align-items: baseline;
  justify-content: space-between;
  gap: var(--space-3);
  margin-bottom: var(--space-4);
}

.panel-head-main {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: var(--space-2);
}

.panel-title {
  margin: 0;
  font-size: var(--text-h4);
  line-height: var(--lh-h4);
  font-weight: 600;
  color: var(--color-neutral-900);
}

/* 口径标识：从今天起算用主色浅底，完整自然周期用中性浅底，文字本身即语义（不只靠颜色） */
.scope-chip {
  display: inline-flex;
  align-items: center;
  padding: 0 var(--space-2);
  font-size: var(--text-caption);
  line-height: var(--lh-caption);
  border: 1px solid transparent;
  border-radius: var(--radius-full);
  white-space: nowrap;
}

.scope-from-today {
  color: var(--color-primary-600);
  background-color: var(--color-primary-50);
  border-color: var(--color-primary-200);
}

.scope-full-period {
  color: var(--color-neutral-700);
  background-color: var(--color-neutral-100);
  border-color: var(--color-neutral-300);
}

.scope-custom {
  color: var(--color-neutral-700);
  background-color: var(--color-neutral-50);
  border-color: var(--color-neutral-300);
}

.mono {
  font-variant-numeric: tabular-nums;
  color: var(--color-neutral-600);
}

.table-footer {
  display: flex;
  align-items: center;
  justify-content: flex-end;
  gap: var(--space-4);
  padding: var(--space-3) var(--space-4);
  background-color: var(--color-neutral-50);
  border: 1px solid var(--color-neutral-200);
  border-top: none;
  border-radius: 0 0 var(--radius-md) var(--radius-md);
}

.footer-hint {
  font-size: var(--text-sm);
  color: var(--color-neutral-600);
  cursor: help;
}

.footer-value {
  font-size: var(--text-body);
  font-weight: 600;
  color: var(--color-neutral-900);
  font-variant-numeric: tabular-nums;
}

.footnote {
  margin: var(--space-4) 0 0;
  font-size: var(--text-caption);
  line-height: var(--lh-caption);
  color: var(--color-neutral-500);
}

.footnote-warn {
  color: var(--color-warning);
}
</style>
