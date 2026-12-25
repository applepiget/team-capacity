<template>
  <div v-loading="loading" class="page">
    <!-- 错误态就地展示原因 + 重试，不用一闪而过的 toast -->
    <div v-if="loadError" class="panel detail-error">
      <p class="detail-error-title">任务加载失败</p>
      <p class="detail-error-desc">{{ loadError }}</p>
      <el-button size="small" @click="load">重新加载</el-button>
    </div>

    <template v-else>
      <!-- 标题卡：编号 / 状态 / 任务名称 / 关键标签在左，操作在右 -->
      <div class="panel hero">
        <div class="hero-top">
          <div class="hero-crumb">
            <el-button size="small" @click="$router.push('/task')">
              <app-icon name="arrow-left" :size="16" />
              <span class="btn-icon-text">返回列表</span>
            </el-button>
            <span class="hero-no">{{ task.taskNo || '—' }}</span>
            <!-- 当天临界点：单个标签替换文案并升级为高亮实心胶囊（品牌主色 + 里程碑旗帜图标），非当天为普通标签 -->
            <el-tag v-if="task.taskId && task.statusHint" class="status-tag--today" size="small">
              <app-icon name="flag" :size="16" />
              <span>{{ task.statusHint }}</span>
            </el-tag>
            <el-tag v-else-if="task.taskId" :type="statusTag(task.status)" size="small">
              {{ task.statusDesc }}
            </el-tag>
          </div>
          <div class="hero-actions">
            <el-button v-if="task.taskId && canEditTask" size="small" @click="handleEdit">编辑</el-button>
            <el-button v-if="task.taskId && canModifyWorkload && !hasDataScopeAll" size="small" @click="workloadVisible = true">
              改工作量
            </el-button>
          </div>
        </div>

        <h2 class="hero-title">{{ task.taskName || '任务详情' }}</h2>

        <div v-if="heroChips.length" class="hero-tags">
          <span v-for="chip in heroChips" :key="chip.label" class="hero-tag">
            <span class="hero-tag-label">{{ chip.label }}</span>
            <span>{{ chip.value }}</span>
          </span>
        </div>
      </div>

      <!-- 关键指标：四卡等分，左右边界与下方卡片对齐（ui.md §7.4） -->
      <div class="stat-row">
        <div v-for="item in metrics" :key="item.key" class="stat-item">
          <span class="stat-icon">
            <app-icon :name="item.icon" :size="20" />
          </span>
          <div class="stat-body">
            <div class="stat-value" :class="{ 'stat-value--text': item.text }">{{ item.value }}</div>
            <div class="stat-label">{{ item.label }}</div>
          </div>
        </div>
      </div>

      <!-- 里程碑进度：三节点横向时间轴，状态用「图标 + 文案」表达，不只靠颜色 -->
      <div class="panel section-panel">
        <div class="section-head">
          <h3 class="section-title">里程碑进度</h3>
          <span class="section-extra">须满足 测试版本时间 ≤ 正式版本时间 ≤ 投产时间</span>
        </div>
        <div class="milestone-track">
          <div v-for="(item, idx) in milestones" :key="item.key" class="milestone-node" :class="'is-' + item.state">
            <span
              v-if="idx < milestones.length - 1"
              class="milestone-line"
              :class="{ 'is-done': milestones[idx + 1] && milestones[idx + 1].state === 'done' }"
            ></span>
            <span class="milestone-dot">
              <app-icon :name="item.icon" :size="16" />
            </span>
            <span class="milestone-label">{{ item.label }}</span>
            <span class="milestone-date">{{ item.date || '—' }}</span>
            <span class="milestone-relative">{{ item.relativeText }}</span>
          </div>
        </div>
      </div>

      <!-- 基本信息 + 任务描述 / 工作量明细：左宽右窄两栏，窄屏自动堆叠 -->
      <div class="detail-columns">
        <div class="detail-col-left">
          <div class="panel">
            <div class="section-head">
              <h3 class="section-title">基本信息</h3>
            </div>
            <div class="field-grid field-grid--3">
              <div v-for="item in basicFields" :key="item.key" class="field-item">
                <span class="field-label">{{ item.label }}</span>
                <span class="field-value">{{ fieldText(item.key) }}</span>
              </div>
            </div>
          </div>

          <!-- 任务描述放在左栏，flex 拉伸填满左栏剩余高度，与右侧工作量明细底部对齐，页面不留空白块 -->
          <div class="panel detail-desc-panel">
            <div class="section-head">
              <h3 class="section-title">任务描述</h3>
            </div>
            <p class="description">{{ task.description || '—' }}</p>
          </div>
        </div>

        <div class="detail-col-right">
          <div class="panel detail-workload-panel">
            <div class="section-head">
              <h3 class="section-title">工作量明细</h3>
              <span class="section-extra">单位：人天</span>
            </div>
            <div class="amount-list">
              <div class="amount-row amount-row--total">
                <span class="amount-label">总工作量</span>
                <span class="amount-value">
                  {{ numText(task.workload) }}<span class="amount-unit">人天</span>
                </span>
              </div>
              <div v-for="item in workloadFields" :key="item.key" class="amount-row">
                <span class="amount-label">{{ item.label }}</span>
                <span class="amount-value">
                  {{ numText(task[item.key]) }}<span class="amount-unit">人天</span>
                </span>
              </div>
              <div class="amount-sub">测试工作量</div>
              <div v-for="item in testWorkloadFields" :key="item.key" class="amount-row">
                <span class="amount-label">{{ item.label }}</span>
                <span class="amount-value">
                  {{ numText(task[item.key]) }}<span class="amount-unit">人天</span>
                </span>
              </div>
              <div class="amount-row">
                <span class="amount-label">功能点数</span>
                <span class="amount-value">{{ numText(task.functionPoint) }}</span>
              </div>
            </div>
          </div>
        </div>
      </div>

      <!-- 需求项：任务下包含的多个需求项及各自开发工作量 -->
      <div class="panel section-panel">
        <div class="section-head">
          <h3 class="section-title">需求项</h3>
          <span class="section-extra">单位：人天 · 共 {{ (task.items || []).length }} 项</span>
        </div>
        <el-table :data="task.items || []" border size="small" empty-text="暂无需求项">
          <el-table-column type="index" label="序号" width="64" />
          <el-table-column prop="itemName" label="需求项名称" min-width="240" show-overflow-tooltip />
          <el-table-column label="功能工作量" width="130" align="right">
            <template slot-scope="scope">{{ numText(scope.row.funcWorkload) }}</template>
          </el-table-column>
          <el-table-column label="非功能工作量" width="140" align="right">
            <template slot-scope="scope">{{ numText(scope.row.nonFuncWorkload) }}</template>
          </el-table-column>
          <el-table-column label="管控工作量" width="130" align="right">
            <template slot-scope="scope">{{ numText(scope.row.controlWorkload) }}</template>
          </el-table-column>
          <el-table-column label="开发工作量" width="130" align="right">
            <template slot-scope="scope">
              <span class="item-dev">{{ numText(scope.row.devWorkload) }}</span>
            </template>
          </el-table-column>
          <el-table-column label="总工作量" width="120" align="right">
            <template slot-scope="scope">{{ numText(scope.row.workload) }}</template>
          </el-table-column>
        </el-table>
        <p class="table-hint">
          任务开发工作量 = 各需求项开发工作量之和（功能 + 非功能 + 管控），共 {{ numText(task.devWorkload) }} 人天；任务总工作量 = 各需求项总工作量之和，共 {{ numText(task.workload) }} 人天。
        </p>
      </div>

      <!-- 参与人 -->
      <div class="panel section-panel">
        <div class="section-head">
          <h3 class="section-title">参与人</h3>
          <span class="section-extra">{{ memberCount }} 人</span>
        </div>
        <!-- 用 min-width 而非 width：全列固定宽会在宽屏下右侧留一大块空白 -->
        <el-table :data="sortedMembers" border size="small" empty-text="暂无参与人">
          <el-table-column prop="personName" label="姓名" min-width="140" />
          <el-table-column label="角色" min-width="110">
            <template slot-scope="scope">
              <el-tag v-if="scope.row.isOwner === 1" type="warning" size="small">负责人</el-tag>
              <span v-else>参与人</span>
            </template>
          </el-table-column>
          <el-table-column label="开发任务" min-width="360">
            <template slot-scope="scope">
              <span v-if="scope.row.devTask" class="dev-task-text">{{ scope.row.devTask }}</span>
              <span v-else class="dev-task-empty">—</span>
            </template>
          </el-table-column>
        </el-table>
        <p v-if="memberCount === 0" class="table-hint">导入任务可暂无参与人，可在「编辑」中补充参与人与负责人。</p>
      </div>

      <!-- 系统信息 -->
      <div class="panel section-panel">
        <div class="section-head">
          <h3 class="section-title">系统信息</h3>
        </div>
        <div class="field-grid field-grid--3">
          <div v-for="item in systemFields" :key="item.key" class="field-item">
            <span class="field-label">{{ item.label }}</span>
            <span class="field-value" :class="{ 'field-value--mono': item.mono }">{{ fieldText(item.key) }}</span>
          </div>
        </div>
      </div>
    </template>

    <task-form-dialog :visible="dialogVisible" :task="task" @close="dialogVisible = false" @saved="handleSaved" />
    <workload-dialog :visible="workloadVisible" :task="task" @close="workloadVisible = false" @saved="handleWorkloadSaved" />
  </div>
</template>

<script>
import { getTaskDetail } from '@/api/taskApi';
import { CODE_SUCCESS, PERM } from '@/constants';
import { statusTag } from '@/constants/task';
import AppIcon from '@/components/AppIcon.vue';
import TaskFormDialog from './TaskFormDialog.vue';
import WorkloadDialog from './WorkloadDialog.vue';

/** 一天的毫秒数：里程碑剩余天数按自然日计算，不涉及时区换算 */
const DAY_MS = 24 * 60 * 60 * 1000;

/**
 * 解析 yyyy-MM-dd 为本地零点日期（不用 new Date('yyyy-MM-dd')：按 UTC 解析会在东八区偏一天）
 * @param {String} text 日期文本
 * @returns {Date|null} 日期，非法或为空返回 null
 */
function parseDate(text) {
  if (!text) {
    return null;
  }
  const parts = String(text).split('-');
  if (parts.length < 3) {
    return null;
  }
  const year = Number(parts[0]);
  const month = Number(parts[1]);
  const day = Number(parts[2]);
  if (!year || !month || !day) {
    return null;
  }
  return new Date(year, month - 1, day);
}

/** 今天零点（本地时区） */
function todayStart() {
  const now = new Date();
  return new Date(now.getFullYear(), now.getMonth(), now.getDate());
}

/**
 * 任务详情：展示该任务的全部字段。
 * 布局自上而下：标题卡 → 关键指标 → 里程碑时间轴 → 两栏（左：基本信息 + 任务描述；右：工作量明细）
 * → 需求项 → 参与人 → 系统信息（不展示任务ID）。
 * 两栏等高：任务描述与工作量明细卡片各自拉伸填满所在栏，短的一侧不再留下页面空白。
 */
export default {
  name: 'TaskDetail',
  components: { AppIcon, TaskFormDialog, WorkloadDialog },
  data() {
    return {
      task: {},
      // 基本信息字段（与 team_task 的任务级文本列一一对应；需求项名称/工作量在「需求项」区展示）
      basicFields: [
        { key: 'taskCategory', label: '任务分类' },
        { key: 'taskType', label: '任务类型' },
        { key: 'softwareCenterReqNo', label: '软件中心需求编号' },
        { key: 'leadDeptName', label: '牵头部门' },
        { key: 'leadProductName', label: '牵头产品' },
        { key: 'plannedBatch', label: '拟定批次' },
        { key: 'taskSheetStatus', label: '任务单状态' },
        { key: 'productEnName', label: '产品英文名称' },
        { key: 'versionDesc', label: '版本情况' },
        { key: 'implDeptName', label: '实施部门名称' },
        { key: 'implTeamName', label: '实施团队名称' }
      ],
      // 开发工作量构成（总工作量单独置顶强调）
      workloadFields: [
        { key: 'funcWorkload', label: '功能工作量' },
        { key: 'nonFuncWorkload', label: '非功能工作量' },
        { key: 'controlWorkload', label: '管控工作量' },
        { key: 'vendorFuncWorkload', label: '厂商功能工作量' },
        { key: 'vendorNonFuncWorkload', label: '厂商非功能工作量' },
        { key: 'branchFuncWorkload', label: '分行功能工作量' },
        { key: 'branchNonFuncWorkload', label: '分行非功能工作量' }
      ],
      // 测试工作量
      testWorkloadFields: [
        { key: 'funcTestWorkload', label: '功能测试工作量' },
        { key: 'nonFuncTestWorkload', label: '非功能测试工作量' },
        { key: 'perfTestWorkload', label: '性能测试工作量' }
      ],
      // 系统信息（不展示任务ID，仅保留业务可读的编号与时间）
      systemFields: [
        { key: 'taskNo', label: '任务编号', mono: true },
        { key: 'createdAt', label: '创建时间' },
        { key: 'updatedAt', label: '更新时间' }
      ],
      loading: false,
      // 非空即详情进入错误态
      loadError: '',
      dialogVisible: false,
      workloadVisible: false
    };
  },
  computed: {
    hasDataScopeAll() {
      return this.$store.getters.hasDataScopeAll;
    },
    /** 编辑按钮：需 task:update，且数据范围 ALL 或本人为任务负责人 */
    canEditTask() {
      return this.$store.getters.hasPermission(PERM.TASK_UPDATE) && (this.hasDataScopeAll || this.isOwner);
    },
    /** 改工作量按钮：需 task:workload，且数据范围 ALL 或本人参与该任务；ALL 范围走编辑入口 */
    canModifyWorkload() {
      return this.$store.getters.hasPermission(PERM.TASK_WORKLOAD) && (this.hasDataScopeAll || this.isMyTask);
    },
    myPersonId() {
      const user = this.$store.getters.userInfo || {};
      return user.personId || '';
    },
    /** 是否为任务负责人（成员角色）：负责人可编辑自己负责的任务，后端同口径校验 */
    isOwner() {
      return !!this.myPersonId && this.task.ownerPersonId === this.myPersonId;
    },
    isMyTask() {
      return !!this.myPersonId && (this.task.members || []).some(item => item.personId === this.myPersonId);
    },
    memberCount() {
      return (this.task.members || []).length;
    },
    /** 参与人列表：负责人排在最前，其余保持原顺序（稳定排序） */
    sortedMembers() {
      const list = (this.task.members || []).slice();
      return list.sort((a, b) => (b && b.isOwner === 1 ? 1 : 0) - (a && a.isOwner === 1 ? 1 : 0));
    },
    /** 标题卡上的关键标签：只展示有值的项，全空时整行不渲染 */
    heroChips() {
      const defs = [
        { label: '分类', value: this.task.taskCategory },
        { label: '类型', value: this.task.taskType },
        { label: '牵头部门', value: this.task.leadDeptName },
        { label: '牵头产品', value: this.task.leadProductName },
        { label: '拟定批次', value: this.task.plannedBatch },
        { label: '实施团队', value: this.task.implTeamName }
      ];
      return defs.filter(item => item.value);
    },
    /** 四张关键指标卡 */
    metrics() {
      return [
        { key: 'workload', icon: 'capacity', label: '总工作量（人天）', value: this.numText(this.task.workload) },
        { key: 'devWorkload', icon: 'task', label: '开发工作量（人天）', value: this.numText(this.task.devWorkload) },
        { key: 'owner', icon: 'person', label: '负责人', value: this.task.ownerPersonName || '—', text: true },
        { key: 'members', icon: 'people', label: '参与人数', value: this.memberCount + ' 人' }
      ];
    },
    /** 三个里程碑节点：state 决定圆点样式，relativeText 用文案表达状态（不只靠颜色） */
    milestones() {
      const today = todayStart();
      const defs = [
        { key: 'ftDate', label: '测试版本时间', date: this.task.ftDate },
        { key: 'releaseDate', label: '正式版本时间', date: this.task.releaseDate },
        { key: 'prodDate', label: '投产时间', date: this.task.prodDate }
      ];
      return defs.map(item => {
        const target = parseDate(item.date);
        if (!target) {
          return Object.assign({}, item, { state: 'empty', icon: 'clock', relativeText: '未设置' });
        }
        const diff = Math.round((target.getTime() - today.getTime()) / DAY_MS);
        if (diff === 0) {
          return Object.assign({}, item, { state: 'today', icon: 'flag', relativeText: '今天' });
        }
        if (diff < 0) {
          return Object.assign({}, item, {
            state: 'done',
            icon: 'check',
            relativeText: '已过 ' + Math.abs(diff) + ' 天'
          });
        }
        return Object.assign({}, item, { state: 'upcoming', icon: 'clock', relativeText: '剩余 ' + diff + ' 天' });
      });
    }
  },
  created() {
    this.load();
  },
  methods: {
    statusTag,
    load() {
      this.loading = true;
      this.loadError = '';
      getTaskDetail({ taskId: this.$route.params.id })
        .then(res => {
          if (res.code === CODE_SUCCESS) {
            this.task = res.data || {};
          } else {
            this.loadError = res.msg || '服务返回异常，请稍后重试';
          }
        })
        .catch(() => {
          this.loadError = '网络异常，请检查网络后重新加载';
        })
        .then(() => {
          this.loading = false;
        });
    },
    handleEdit() {
      this.dialogVisible = true;
    },
    handleSaved() {
      this.dialogVisible = false;
      this.load();
    },
    handleWorkloadSaved() {
      this.workloadVisible = false;
      this.load();
    },
    /**
     * 文本字段展示：空值统一显示「—」（不把 undefined 直接渲染到页面）
     * @param {String} key 字段名
     * @returns {String} 展示文本
     */
    fieldText(key) {
      const value = this.task[key];
      if (value === null || value === undefined || value === '') {
        return '—';
      }
      return value;
    },
    /**
     * 数值字段展示：null 显示「—」而不是 0（「未填写」与「为零」不能混）
     * @param {*} value 数值
     * @returns {String|Number} 展示值
     */
    numText(value) {
      if (value === null || value === undefined || value === '') {
        return '—';
      }
      return value;
    }
  }
};
</script>

<style scoped>
/* 需求项表中的开发工作量：加粗突出（任务级工作量由其汇总） */
.item-dev {
  font-weight: 600;
  color: var(--color-neutral-900);
}

/* ---------- 标题卡 ---------- */
.hero-top {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: var(--space-4);
  flex-wrap: wrap;
}

.hero-crumb {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: var(--space-3);
  min-width: 0;
}

.btn-icon-text {
  margin-left: var(--space-1);
}

/* 编号筹码：浅灰底 + 等宽数字，作为标识比正文低一档存在感 */
.hero-no {
  padding: var(--space-1) var(--space-2);
  font-size: var(--text-sm);
  line-height: var(--lh-sm);
  color: var(--color-neutral-700);
  font-variant-numeric: tabular-nums;
  background-color: var(--color-neutral-50);
  border: 1px solid var(--color-neutral-200);
  border-radius: var(--radius-sm);
}

.hero-actions {
  display: flex;
  flex: 0 0 auto;
  align-items: center;
  gap: var(--space-2);
}

.hero-title {
  margin: var(--space-4) 0 0;
  font-size: var(--text-h2);
  line-height: var(--lh-h2);
  font-weight: 600;
  color: var(--color-neutral-900);
  word-break: break-word;
}

.hero-tags {
  display: flex;
  flex-wrap: wrap;
  gap: var(--space-2);
  margin-top: var(--space-3);
}

.hero-tag {
  display: inline-flex;
  align-items: center;
  gap: var(--space-1);
  padding: var(--space-1) var(--space-2);
  font-size: var(--text-caption);
  line-height: var(--lh-caption);
  color: var(--color-neutral-700);
  background-color: var(--color-neutral-50);
  border: 1px solid var(--color-neutral-200);
  border-radius: var(--radius-sm);
}

.hero-tag-label {
  color: var(--color-neutral-500);
}

/* ---------- 关键指标卡（与人员页统计卡同一形态，ui.md §7.4） ---------- */
.stat-row {
  display: flex;
  gap: var(--space-4);
  margin-top: var(--space-4);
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
  color: var(--color-primary-600);
  background-color: var(--color-primary-50);
  border-radius: var(--radius-md);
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
  white-space: nowrap;
}

/* 日期区间/姓名等长文本指标降一档字号，保持 24px 行高避免四卡高度不齐 */
.stat-value--text {
  display: block;
  overflow: hidden;
  font-size: var(--text-h4);
  line-height: var(--lh-h2);
  text-overflow: ellipsis;
}

.stat-label {
  margin-top: var(--space-1);
  font-size: var(--text-sm);
  line-height: var(--lh-sm);
  color: var(--color-neutral-500);
}

/* ---------- 通用分节卡片 ---------- */
.section-panel {
  margin-top: var(--space-4);
}

.section-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: var(--space-3);
  margin-bottom: var(--space-4);
}

/* 节标题左侧 3px 主色竖条：给长页面一个固定的视觉锚点 */
.section-title {
  position: relative;
  margin: 0;
  padding-left: var(--space-3);
  font-size: var(--text-h4);
  line-height: var(--lh-h4);
  font-weight: 600;
  color: var(--color-neutral-900);
}

.section-title::before {
  content: '';
  position: absolute;
  top: 4px;
  bottom: 4px;
  left: 0;
  width: 3px;
  border-radius: var(--radius-full);
  background-color: var(--color-primary-600);
}

.section-extra {
  font-size: var(--text-caption);
  line-height: var(--lh-caption);
  color: var(--color-neutral-500);
}

/* ---------- 里程碑时间轴 ---------- */
.milestone-track {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
}

.milestone-node {
  position: relative;
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: var(--space-1);
  padding: 0 var(--space-2);
  text-align: center;
}

/* 连接线：从本节点圆心延伸到下一节点圆心，位于圆点下层 */
.milestone-line {
  position: absolute;
  top: 15px;
  left: 50%;
  width: 100%;
  height: 2px;
  background-color: var(--color-neutral-200);
}

.milestone-line.is-done {
  background-color: var(--color-success-border);
}

.milestone-dot {
  position: relative;
  z-index: 1;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 32px;
  height: 32px;
  color: var(--color-neutral-500);
  background-color: var(--color-neutral-0);
  border: 1px solid var(--color-neutral-300);
  border-radius: var(--radius-full);
}

.milestone-node.is-done .milestone-dot {
  color: var(--color-success);
  background-color: var(--color-success-bg);
  border-color: var(--color-success-border);
}

.milestone-node.is-today .milestone-dot {
  color: var(--color-primary-600);
  background-color: var(--color-primary-50);
  border-color: var(--color-primary-300);
}

.milestone-node.is-empty .milestone-dot {
  border-style: dashed;
}

.milestone-label {
  margin-top: var(--space-2);
  font-size: var(--text-sm);
  line-height: var(--lh-sm);
  color: var(--color-neutral-600);
}

.milestone-date {
  font-size: var(--text-h4);
  line-height: var(--lh-h4);
  font-weight: 600;
  color: var(--color-neutral-900);
  font-variant-numeric: tabular-nums;
}

.milestone-relative {
  font-size: var(--text-caption);
  line-height: var(--lh-caption);
  color: var(--color-neutral-500);
}

/* ---------- 两栏区：左栏（基本信息 + 任务描述，宽） / 工作量明细（窄） ----------
 * 两栏等高（stretch）：短的一侧由内部卡片 flex 拉伸填满，避免任务描述下方或工作量明细下方
 * 露出一块页面空白；两栏底部始终对齐。 */
.detail-columns {
  display: grid;
  grid-template-columns: minmax(0, 3fr) minmax(0, 2fr);
  gap: var(--space-4);
  align-items: stretch;
  margin-top: var(--space-4);
}

/* 栏容器自身是 grid 子项，min-width:0 防止长描述文字把栏撑宽；min-height:0 让内部 flex 能按网格行高收缩 */
.detail-col-left,
.detail-col-right {
  display: flex;
  flex-direction: column;
  min-width: 0;
  min-height: 0;
}

/* 左栏内两张卡片保持统一间距（全局 .panel + .panel 已给顶距，这里只做显式兜底） */
.detail-col-left > .panel + .panel {
  margin-top: var(--space-4);
}

/* 任务描述（左）与工作量明细（右）各自占满所在栏的剩余高度，两栏底部对齐不留空白 */
.detail-desc-panel,
.detail-workload-panel {
  flex: 1 1 auto;
}

.field-grid {
  display: grid;
  gap: var(--space-4) var(--space-5);
}

.field-grid--3 {
  grid-template-columns: repeat(3, minmax(0, 1fr));
}

.field-grid--4 {
  grid-template-columns: repeat(4, minmax(0, 1fr));
}

.field-item {
  display: flex;
  flex-direction: column;
  gap: var(--space-1);
  min-width: 0;
}

.field-label {
  font-size: var(--text-caption);
  line-height: var(--lh-caption);
  color: var(--color-neutral-500);
}

.field-value {
  font-size: var(--text-body);
  line-height: var(--lh-body);
  color: var(--color-neutral-800);
  word-break: break-word;
}

.field-value--mono {
  color: var(--color-neutral-600);
  font-variant-numeric: tabular-nums;
}

/* ---------- 工作量明细 ---------- */
.amount-list {
  display: flex;
  flex-direction: column;
}

.amount-row {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: var(--space-3);
  padding: var(--space-2) 0;
  font-size: var(--text-sm);
  line-height: var(--lh-sm);
  border-bottom: 1px solid var(--color-neutral-100);
}

.amount-row:last-child {
  border-bottom: 0;
}

.amount-label {
  color: var(--color-neutral-600);
}

.amount-value {
  color: var(--color-neutral-900);
  font-variant-numeric: tabular-nums;
}

.amount-unit {
  margin-left: var(--space-1);
  font-size: var(--text-caption);
  color: var(--color-neutral-500);
}

/* 总工作量置顶强调：唯一使用主色放大的数值（与指标卡同口径） */
.amount-row--total {
  align-items: center;
  padding: 0 0 var(--space-3);
  border-bottom: 1px solid var(--color-neutral-200);
}

.amount-row--total .amount-label {
  font-size: var(--text-body);
  line-height: var(--lh-body);
  font-weight: 600;
  color: var(--color-neutral-900);
}

.amount-row--total .amount-value {
  font-size: var(--text-h3);
  line-height: var(--lh-h3);
  font-weight: 600;
  color: var(--color-primary-600);
}

.amount-sub {
  margin-top: var(--space-2);
  padding: var(--space-3) 0 var(--space-1);
  font-size: var(--text-caption);
  line-height: var(--lh-caption);
  color: var(--color-neutral-500);
  border-top: 1px solid var(--color-neutral-200);
}

/* ---------- 描述 / 表格提示 ---------- */
.description {
  margin: 0;
  font-size: var(--text-body);
  line-height: 1.7;
  color: var(--color-neutral-700);
  white-space: pre-wrap;
  word-break: break-word;
}

.dev-task-text { display: block; line-height: var(--lh-sm); color: var(--color-neutral-700); white-space: pre-wrap; word-break: break-word; }
.dev-task-empty { color: var(--color-neutral-400); }
.table-hint {
  margin: var(--space-2) 0 0;
  font-size: var(--text-caption);
  line-height: var(--lh-caption);
  color: var(--color-neutral-500);
}

/* ---------- 错误态 ---------- */
.detail-error {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: var(--space-2);
  padding: var(--space-12) var(--space-4);
  text-align: center;
}

.detail-error-title {
  margin: 0;
  font-size: var(--text-body);
  line-height: var(--lh-body);
  font-weight: 500;
  color: var(--color-neutral-800);
}

.detail-error-desc {
  margin: 0 0 var(--space-2);
  font-size: var(--text-sm);
  line-height: var(--lh-sm);
  color: var(--color-neutral-500);
}
</style>
