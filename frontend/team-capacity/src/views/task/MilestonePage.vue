<template>
  <div class="page">
    <h2 class="page-title">里程碑提醒</h2>

    <div class="toolbar">
      <div class="filters">
        <span class="filter-label">期限</span>
        <!-- 用按钮而不是 el-radio-group：高亮的必须是「实际生效」的期限，
             而生效值在未选择时来自后端回显，radio 的 v-model 只能表达「用户点过什么」 -->
        <div class="chip-range">
          <button
            v-for="option in dayOptions"
            :key="option.value"
            type="button"
            class="chip"
            :class="{ on: activeDays === option.value }"
            @click="selectDays(option.value)"
          >{{ option.label }}</button>
        </div>
        <span class="text-muted">未点选时由系统配置决定（当前 {{ configuredHint }}）</span>
      </div>
      <el-button size="small" :loading="loading" @click="load">刷新</el-button>
    </div>

    <div class="panel">
      <div class="panel-head">
        <h3 class="panel-title">到期清单</h3>
        <span class="text-muted" v-if="data">共 {{ data.list.length }} 个任务</span>
      </div>

      <el-table v-if="data || loading || loadError" :data="data ? data.list : []" border size="small">
        <template slot="empty">
          <table-empty
            :loading="loading"
            :error="loadError"
            error-title="里程碑提醒加载失败"
            :empty-text="'未来 ' + displayDays + ' 天没有要交付的里程碑节点'"
            empty-hint="可以把期限放宽到 14 天或 30 天；里程碑日期在任务的编辑弹窗里维护。"
            @retry="load"
          />
        </template>
        <el-table-column label="任务编号" width="150">
          <template slot-scope="scope">
            <span class="num">{{ scope.row.taskNo || '—' }}</span>
          </template>
        </el-table-column>
        <el-table-column label="任务名称" min-width="180" show-overflow-tooltip>
          <template slot-scope="scope">
            <router-link class="cell-link" :to="'/task/detail/' + scope.row.taskId">
              {{ scope.row.taskName }}
            </router-link>
          </template>
        </el-table-column>
        <el-table-column label="里程碑" width="140">
          <template slot-scope="scope">
            <!-- 三类里程碑统一用同一面旗帜图标（与详情页「今天」标记同款），只靠配色 + 文案区分类型，
                 避免 check / done / flag 混用导致同一列标签视觉不统一 -->
            <span class="milestone-pill" :class="milestoneClass(scope.row.milestoneType)">
              <app-icon name="flag" :size="14" />
              <span>{{ typeLabel(scope.row) }}</span>
            </span>
          </template>
        </el-table-column>
        <el-table-column label="到期日" width="128">
          <template slot-scope="scope">
            <span class="num">{{ scope.row.milestoneDate }}</span>
          </template>
        </el-table-column>
        <!-- 剩余时间：与「里程碑」列同款胶囊（圆角全满 + 时钟图标 + 加粗），颜色只是辅助，文字自带「今天 / 明天 / N 天」 -->
        <el-table-column label="剩余时间" width="112">
          <template slot-scope="scope">
            <span class="days-tag" :class="daysClass(scope.row.daysLeft)">
              <app-icon name="clock" :size="14" />
              <span>{{ daysLeftText(scope.row.daysLeft) }}</span>
            </span>
          </template>
        </el-table-column>
        <!-- 状态标签与任务列表保持一致：当天临界点用高亮胶囊替换文案，其余用普通状态标签 -->
        <el-table-column label="状态" width="130">
          <template slot-scope="scope">
            <el-tag v-if="scope.row.statusHint" class="status-tag--today" size="small">
              <app-icon name="flag" :size="16" />
              <span>{{ scope.row.statusHint }}</span>
            </el-tag>
            <el-tag v-else :type="statusTag(scope.row.status)" size="small">{{ scope.row.statusDesc }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="80">
          <template slot-scope="scope">
            <router-link class="link-like" :to="'/task/detail/' + scope.row.taskId">详情</router-link>
          </template>
        </el-table-column>
      </el-table>

      <p v-if="data" class="footnote">
        窗口为「今天 ~ 今天 + {{ data.days }} 天」，两端都含。同一任务若多个节点都落在窗口内，
        只显示更早的那个；同一天则按「功能测试版 → 正式版 → 投产」优先。
      </p>
    </div>
  </div>
</template>

<script>
import { getMilestoneUpcoming } from '@/api/taskApi';
import { CODE_SUCCESS } from '@/constants';
import { MILESTONE_DAYS_PRESET, MILESTONE_DAYS_STYLE,
  MILESTONE_TYPE_OPTIONS, statusTag as statusTagType } from '@/constants/task';
import TableEmpty from '@/components/TableEmpty.vue';

/**
 * 里程碑提醒（`/milestone`，P1 · API-12）。
 *
 * <p>「未来 N 天」的 N 一律取接口回显的 {@code days}：未选期限时后端按系统配置补齐，
 * 页面自己写死 7 会出现「配置改成 14、标题还写 7 天」的双口径。</p>
 *
 * <p>去重、取最近节点、排除终态都在后端完成，本页只做排序后的渲染，
 * 不再对返回结果做任何过滤或聚合。</p>
 */
export default {
  name: 'MilestonePage',
  components: { TableEmpty },
  data() {
    return {
      // null = 不传，交给系统配置；组件第一次加载就走这条路径
      days: null,
      loading: false,
      loadError: '',
      data: null,
      // 上一次成功拿到的生效天数，用于「未选择」时展示配置值
      lastResolvedDays: null
    };
  },
  computed: {
    /**
     * 快捷期限选项：3 / 7 / 14 / 30 天。
     * @returns {Array} [{ value, label }]
     */
    dayOptions() {
      return MILESTONE_DAYS_PRESET.map(value => ({ value, label: value + ' 天' }));
    },

    /**
     * 页面实际生效的期限：用户点过就用点的，没点过就用后端回显的配置值。
     * 高亮与页头文案都读这一个字段，避免「按钮高亮 14 天、标题写 7 天」。
     * @returns {number|null} 天数
     */
    activeDays() {
      if (this.days !== null) {
        return this.days;
      }
      return this.data && this.data.days !== undefined ? this.data.days : null;
    },

    /**
     * 页头展示的天数：选了就用选的，没选就用后端回显的生效值。
     * @returns {number|string} 天数
     */
    displayDays() {
      if (this.activeDays !== null) {
        return this.activeDays;
      }
      return this.lastResolvedDays === null ? '—' : this.lastResolvedDays;
    },

    /**
     * 配置提示文案：未加载时给兜底文案，不猜一个默认值。
     * @returns {string} 如「7 天」
     */
    configuredHint() {
      return this.lastResolvedDays === null ? '见系统配置' : this.lastResolvedDays + ' 天';
    }
  },
  created() {
    this.load();
  },
  methods: {
    load() {
      this.loading = true;
      this.loadError = '';
      const payload = this.days === null ? {} : { days: this.days };
      getMilestoneUpcoming(payload)
        .then(res => {
          if (res.code === CODE_SUCCESS) {
            this.data = res.data;
            this.lastResolvedDays = res.data.days;
            return;
          }
          // 失败时清空列表：旧结果留在表里、错误又只藏在空态里，会被读成「今天没事」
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
     * 切换期限并重查。同一期限重复点击不再发请求（只有「刷新」用于重查）。
     * @param {number} value 天数
     */
    selectDays(value) {
      if (this.days === value) {
        return;
      }
      this.days = value;
      this.load();
    },

    /**
     * 里程碑类型文案：优先后端下发，缺字段时回退到本地常量（历史数据兜底）。
     * @param {Object} row 行数据
     * @returns {string} 文案
     */
    typeLabel(row) {
      if (row.milestoneTypeDesc) {
        return row.milestoneTypeDesc;
      }
      const matched = MILESTONE_TYPE_OPTIONS.filter(item => item.value === row.milestoneType)[0];
      return matched ? matched.label : '';
    },

    /**
     * 里程碑胶囊配色：测试版蓝、正式版琥珀、投产主色红，与状态标签语义区分。
     * @param {number} type 里程碑类型码（1 功能测试版 / 2 正式版 / 3 投产）
     * @returns {string} 样式类名
     */
    milestoneClass(type) {
      if (type === 1) {
        return 'milestone-pill--ft';
      }
      if (type === 2) {
        return 'milestone-pill--release';
      }
      if (type === 3) {
        return 'milestone-pill--prod';
      }
      return 'milestone-pill--plain';
    },

    /**
     * 剩余天数文案。
     * @param {number} daysLeft 剩余天数
     * @returns {string} 今天 / 明天 / N 天
     */
    daysLeftText(daysLeft) {
      if (daysLeft === 0) {
        return '今天';
      }
      if (daysLeft === 1) {
        return '明天';
      }
      return daysLeft + ' 天';
    },

    /**
     * 剩余天数的配色档位（只影响颜色，文案已表达语义）。
     * @param {number} daysLeft 剩余天数
     * @returns {string} class 名
     */
    daysClass(daysLeft) {
      const matched = MILESTONE_DAYS_STYLE.filter(item => Number(daysLeft) <= item.max)[0];
      return matched ? matched.className : 'days-plain';
    },

    /**
     * @param {number} status 状态码
     * @returns {string} el-tag type
     */
    statusTag(status) {
      return statusTagType(status);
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
  flex-wrap: wrap;
  align-items: center;
  gap: var(--space-3);
}

.filter-label {
  font-size: var(--text-sm);
  line-height: var(--lh-sm);
  color: var(--color-neutral-600);
}

/* 期限快捷段：28px 高、圆角全满，选中态用主色浅底 + 边框，不只靠颜色（字重也变） */
.chip-range {
  display: inline-flex;
  gap: var(--space-2);
}

.chip {
  height: 28px;
  padding: 0 var(--space-3);
  font-family: inherit;
  font-size: var(--text-sm);
  line-height: 1;
  color: var(--color-neutral-600);
  background-color: var(--color-neutral-0);
  border: 1px solid var(--color-neutral-300);
  border-radius: var(--radius-full);
  cursor: pointer;
  white-space: nowrap;
}

.chip:hover {
  border-color: var(--color-primary-200);
  color: var(--color-primary-600);
}

.chip:focus-visible {
  outline: none;
  box-shadow: var(--shadow-focus);
}

.chip.on {
  font-weight: 500;
  color: var(--color-primary-600);
  background-color: var(--color-primary-50);
  border-color: var(--color-primary-200);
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

/* 里程碑胶囊：浅底 + 同色细边框 + 图标加粗文字，比纯文字更醒目，且三类节点一眼可区分 */
.milestone-pill {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  height: 24px;
  padding: 0 var(--space-3);
  font-size: var(--text-sm);
  line-height: 1;
  font-weight: 600;
  border: 1px solid transparent;
  border-radius: var(--radius-full);
  white-space: nowrap;
}

.milestone-pill--ft {
  color: var(--color-info);
  background-color: var(--color-info-bg);
  border-color: var(--color-info-border);
}

.milestone-pill--release {
  color: var(--color-warning);
  background-color: var(--color-warning-bg);
  border-color: var(--color-warning-border);
}

.milestone-pill--prod {
  color: var(--color-primary-700);
  background-color: var(--color-primary-50);
  border-color: var(--color-primary-200);
}

.milestone-pill--plain {
  color: var(--color-neutral-600);
  background-color: var(--color-neutral-100);
  border-color: var(--color-neutral-200);
}

/* 剩余时间标签：与「里程碑」列同款胶囊（圆角全满 + 14px 图标 + 600 字重、24px 高），比原先的
   小方块更醒目且两列视觉语言统一；三档只换配色（今天红 / 3 天内琥珀 / 其余灰），
   文案本身已表达「今天 / 明天 / N 天」，去掉颜色也能读。 */
.days-tag {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  height: 24px;
  padding: 0 var(--space-3);
  font-size: var(--text-sm);
  line-height: 1;
  font-weight: 600;
  font-variant-numeric: tabular-nums;
  border: 1px solid transparent;
  border-radius: var(--radius-full);
  white-space: nowrap;
}

.days-now {
  color: var(--color-danger);
  background-color: var(--color-danger-bg);
  border-color: var(--color-danger-border);
}

.days-soon {
  color: var(--color-warning);
  background-color: var(--color-warning-bg);
  border-color: var(--color-warning-border);
}

.days-plain {
  color: var(--color-neutral-600);
  background-color: var(--color-neutral-100);
  border-color: var(--color-neutral-200);
}

.cell-link {
  color: var(--color-primary-600);
  text-decoration: none;
}

.cell-link:hover {
  color: var(--color-primary-700);
  text-decoration: underline;
}

.link-like {
  color: var(--color-primary-600);
  text-decoration: none;
}

.link-like:hover {
  text-decoration: underline;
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
</style>
