<template>
  <div class="page" :class="{ 'is-embedded': embedded }">
    <div v-if="!embedded" class="page-head">
      <h2 class="page-title">主观评价</h2>
      <p class="page-desc">仅系统管理员与团队负责人可访问；按年度 / 季度 / 月度展示全部参评成员，点击「评价」提交当前周期主观分；同一周期内最新一条为该成员当前主观分，历史评价保留。</p>
    </div>


    <el-tabs v-model="tab" class="eval-tabs" @tab-click="handleTab">
      <el-tab-pane label="成员评价" name="members">
        <div class="summary-row">
          <div class="summary-card">
            <span class="summary-label">统计周期</span>
            <span class="summary-value summary-value--text">{{ overview.periodLabel || '—' }}</span>
          </div>
          <div class="summary-card">
            <span class="summary-label">参评成员</span>
            <span class="summary-value">{{ overview.participantCount || 0 }}<i>人</i></span>
          </div>
          <div class="summary-card">
            <span class="summary-label">已评价</span>
            <span class="summary-value summary-value--ok">{{ overview.evaluatedCount || 0 }}<i>人</i></span>
          </div>
          <div class="summary-card">
            <span class="summary-label">待评价</span>
            <span class="summary-value" :class="{ 'summary-value--warn': pendingCount > 0 }">{{ pendingCount }}<i>人</i></span>
          </div>
        </div>

        <div class="panel">
          <div v-if="memberError" class="error-bar">
            <span>{{ memberError }}</span><el-button type="text" @click="loadOverview">重试</el-button>
          </div>

          <div class="rank-toolbar">
            <span class="rank-hint">
              {{ readonly
                ? '历史周期只读，仅可查看排名与评价结果。'
                : '拖拽行首手柄调整顺序（自动重排 1、2、3…）；也可直接修改名次数字，允许多人同名利并列。保存后按当前周期生效。' }}
            </span>
            <div v-if="!readonly" class="rank-actions">
              <span v-if="rankDirty" class="rank-dirty">有未保存的排名调整</span>
              <el-button size="small" :disabled="!rankDirty || rankSaving" @click="resetRanks">重置</el-button>
              <el-button type="primary" size="small" :loading="rankSaving" :disabled="!rankDirty" @click="saveRanks">
                保存排名
              </el-button>
            </div>
          </div>

          <div class="rank-table" :class="{ 'is-readonly': readonly }">
            <div class="rank-head">
              <span class="col-rank">名次</span>
              <span class="col-member">成员</span>
              <span class="col-score">当前主观分</span>
              <span class="col-time">最近评价时间</span>
              <span class="col-evaluator">评分人</span>
              <span class="col-count">周期内评价次数</span>
              <span class="col-remark">最近评价备注</span>
              <span class="col-op">操作</span>
            </div>
            <div v-if="memberLoading" class="rank-loading">加载中…</div>
            <template v-else>
              <div v-if="!members.length" class="table-empty">当前没有参评成员</div>
              <div
                v-for="(row, index) in members"
                :key="row.personId"
                class="rank-row"
                :class="{
                  'is-dragging': dragIndex === index,
                  'is-over': dragOverIndex === index && dragIndex !== index,
                  'is-self': row.self
                }"
                @dragover.prevent="onDragOver(index)"
                @drop.prevent="onDrop(index)"
              >
                <span class="col-rank">
                  <span
                    v-if="!readonly"
                    class="drag-handle"
                    title="按住拖拽调整顺序"
                    draggable="true"
                    @dragstart="onDragStart(index, $event)"
                    @dragend="onDragEnd"
                  >
                    <app-icon name="drag" :size="16" />
                  </span>
                  <el-input
                    v-if="!readonly"
                    class="rank-input"
                    size="mini"
                    :value="row.rankNo"
                    maxlength="3"
                    @input="onRankInput(row, $event)"
                    @change="commitRank(row)"
                  />
                  <span v-else class="rank-badge">{{ row.rankNo }}</span>
                </span>
                <span class="col-member member-cell">
                  <span class="member-avatar">{{ initial(row.personName) }}</span>
                  <span class="member-name">{{ row.personName }}</span>
                </span>
                <span class="col-score">
                  <span v-if="row.score !== null && row.score !== undefined" class="contribution">{{ fixed2(row.score) }}</span>
                  <span v-else class="pending-tag">待评价</span>
                </span>
                <span class="col-time">
                  <span v-if="row.evaluatedAt" class="num">{{ row.evaluatedAt }}</span>
                  <span v-else class="muted-text">—</span>
                </span>
                <span class="col-evaluator">
                  <span v-if="row.evaluatorName">{{ row.evaluatorName }}</span>
                  <span v-else class="muted-text">—</span>
                </span>
                <span class="col-count"><span class="num">{{ row.evaluationCount || 0 }} 次</span></span>
                <span class="col-remark">
                  <span v-if="row.remark" :title="row.remark">{{ row.remark }}</span>
                  <span v-else class="muted-text">—</span>
                </span>
                <span class="col-op">
                  <el-button
                    v-if="row.canEvaluate"
                    type="text"
                    class="op-btn"
                    @click="openEvaluation(row)"
                  >评价</el-button>
                  <span v-else-if="row.self" class="muted-text">本人不可自评</span>
                  <span v-else class="muted-text">—</span>
                </span>
              </div>
            </template>
          </div>
          <p class="table-foot">
            共 {{ members.length }} 名参评成员；{{ readonly ? '历史周期只读，仅可查看评价结果。' : '评价提交后按评价时间归属到对应月度 / 季度 / 年度。' }}
          </p>
        </div>
      </el-tab-pane>

      <el-tab-pane label="评价记录" name="records">
        <div class="panel">
          <div class="filter-row">
            <el-input v-model="query.evaluateeName" placeholder="被评人姓名" clearable style="width: 160px" />
            <el-input v-model="query.evaluatorName" placeholder="评分人姓名（如 系统管理员）" clearable style="width: 200px" />
            <el-date-picker
              v-model="dateRange"
              type="daterange"
              value-format="yyyy-MM-dd HH:mm:ss"
              :default-time="['00:00:00', '23:59:59']"
              start-placeholder="开始日期"
              end-placeholder="结束日期"
              style="width: 260px"
            />
            <el-button type="primary" @click="reloadRecords">查询</el-button>
            <el-button type="text" @click="reset">重置</el-button>
          </div>

          <div v-if="loadError" class="error-bar">
            <span>{{ loadError }}</span><el-button type="text" @click="reloadRecords">重试</el-button>
          </div>

          <el-table v-loading="loading" :data="rows" border class="eval-table">
            <template slot="empty"><div class="table-empty">当前筛选条件下没有主观评价记录</div></template>
            <el-table-column label="评价时间" width="170" align="left">
              <template slot-scope="scope"><span class="num">{{ scope.row.evaluatedAt }}</span></template>
            </el-table-column>
            <el-table-column label="年度" width="80" prop="statYear" align="left" />
            <el-table-column label="被评人" min-width="120" prop="evaluateeName" align="left" />
            <el-table-column label="分数" width="110" align="left">
              <template slot-scope="scope"><span class="contribution">{{ fixed2(scope.row.score) }}</span></template>
            </el-table-column>
            <el-table-column label="评分人" min-width="130" prop="evaluatorName" align="left" />
            <el-table-column label="备注" min-width="240" align="left">
              <template slot-scope="scope">
                <span v-if="scope.row.remark" :title="scope.row.remark">{{ scope.row.remark }}</span>
                <span v-else class="muted-text">—</span>
              </template>
            </el-table-column>
          </el-table>

          <div class="pager">
            <el-pagination
              background
              :current-page="pageNo"
              :page-size="pageSize"
              :page-sizes="[10, 20, 50, 100]"
              :total="total"
              layout="total, sizes, prev, pager, next"
              @current-change="handlePage"
              @size-change="handleSize"
            />
          </div>
        </div>
      </el-tab-pane>
    </el-tabs>

    <evaluation-dialog
      ref="evaluationDialog"
      :visible.sync="evalVisible"
      :participants="members"
      :preset-person="presetPerson"
      @success="onEvaluated"
    />
  </div>
</template>

<script>
import { CODE_SUCCESS } from '@/constants';
import { getEvaluationOverview, listEvaluations, saveEvaluationRank } from '@/api/lineApi';
import EvaluationDialog from '@/components/line/EvaluationDialog.vue';

/**
 * 主观评价视图：嵌入在「条线排名」右侧（仅系统管理员与团队负责人可见）。
 * 周期由父级条线排名页统一下发（props），成员评价页签按周期展示全部参评成员及当前主观分，
 * 每行可发起评价；评价记录页签保留历史筛选与分页。
 */
export default {
  name: 'LineEvaluation',
  components: { EvaluationDialog },
  props: {
    /** 是否以嵌入方式展示在条线排名右侧（隐藏页头与独立周期条） */
    embedded: { type: Boolean, default: false },
    /** 统计年度（由父级统一下发） */
    year: { type: Number, default: null },
    /** 周期粒度 */
    periodType: { type: String, default: 'YEAR' },
    /** 周期期号 */
    periodNo: { type: Number, default: null }
  },
  data() {
    return {
      loading: false,
      loadError: '',
      memberLoading: false,
      memberError: '',
      setting: null,
      overview: {
        periodLabel: '',
        participantCount: 0,
        evaluatedCount: 0,
        pendingCount: 0
      },
      members: [],
      readonly: false,
      tab: 'members',
      query: { evaluateeName: '', evaluatorName: '' },
      dateRange: null,
      pageNo: 1,
      pageSize: 20,
      total: 0,
      rows: [],
      evalVisible: false,
      presetPerson: null,
      dragIndex: -1,
      dragOverIndex: -1,
      rankSaving: false,
      savedSignature: ''
    };
  },
  computed: {
    pendingCount() {
      return Number(this.overview.pendingCount || 0);
    },
    periodKey() {
      return [this.year, this.periodType, this.periodNo].join('|');
    },
    /** 当前名次顺序是否与已保存版本不同 */
    rankDirty() {
      if (this.readonly || !this.members.length) {
        return false;
      }
      return this.rankSignature() !== this.savedSignature;
    }
  },
  watch: {
    /** 父级切换年度 / 粒度 / 期号时同步重载（成员评价与评价记录都按新周期刷新） */
    periodKey() {
      this.pageNo = 1;
      this.loadOverview();
      if (this.tab === 'records') {
        this.reloadRecords();
      }
    }
  },
  created() {
    // 父级首个响应回来前 props 可能为空，可先按默认当前周期加载一次
    this.loadOverview();
  },
  methods: {
    fixed2(value) {
      return Number(value == null ? 0 : value).toFixed(2);
    },
    initial(name) {
      return name ? String(name).slice(0, 1) : '—';
    },
    periodParams() {
      const params = { periodType: this.periodType };
      if (this.year) params.year = this.year;
      if (this.periodType !== 'YEAR' && this.periodNo) params.periodNo = this.periodNo;
      return params;
    },
    loadOverview() {
      this.memberLoading = true;
      this.memberError = '';
      getEvaluationOverview(this.periodParams())
        .then(res => {
          if (res.code === CODE_SUCCESS) {
            const data = res.data || {};
            this.setting = data.setting || null;
            this.overview = {
              periodLabel: data.periodLabel || '',
              participantCount: data.participantCount || 0,
              evaluatedCount: data.evaluatedCount || 0,
              pendingCount: data.pendingCount || 0
            };
            this.members = data.members || [];
            this.readonly = !!data.readonly;
            this.prepareRanks();
            if (this.tab === 'records') {
              this.reloadRecords();
            }
          } else {
            this.memberError = res.msg || '主观评价加载失败';
          }
        })
        .catch(err => {
          this.memberError = (err && err.message) || '主观评价加载失败';
        })
        .then(() => {
          this.memberLoading = false;
        });
    },
    handleTab() {
      if (this.tab === 'records') {
        this.reloadRecords();
      } else {
        this.loadOverview();
      }
    },
    reloadRecords() {
      this.loading = true;
      this.loadError = '';
      const params = Object.assign({}, this.query, this.periodParams(), {
        startTime: this.dateRange && this.dateRange.length ? this.dateRange[0] : null,
        endTime: this.dateRange && this.dateRange.length ? this.dateRange[1] : null,
        pageNo: this.pageNo,
        pageSize: this.pageSize
      });
      listEvaluations(params)
        .then(res => {
          if (res.code === CODE_SUCCESS) {
            this.rows = res.data.list || [];
            this.total = res.data.total || 0;
          } else {
            this.loadError = res.msg || '评价记录加载失败';
          }
        })
        .catch(err => {
          this.loadError = (err && err.message) || '评价记录加载失败';
        })
        .then(() => {
          this.loading = false;
        });
    },
    reset() {
      this.query = { evaluateeName: '', evaluatorName: '' };
      this.dateRange = null;
      this.pageNo = 1;
      this.reloadRecords();
    },
    handlePage(pageNo) {
      this.pageNo = pageNo;
      this.reloadRecords();
    },
    handleSize(pageSize) {
      this.pageSize = pageSize;
      this.pageNo = 1;
      this.reloadRecords();
    },
    /** 名次签名：按当前展示顺序记录 personId:rankNo，用于判断是否有未保存调整 */
    rankSignature() {
      return (this.members || []).map(m => m.personId + ':' + m.rankNo).join('|');
    },
    /** 规整名次：已保存名次保留（允许并列），未保存的成员顺延排在末尾，再按名次稳定排序 */
    prepareRanks() {
      const list = this.members || [];
      let max = 0;
      list.forEach(m => {
        const r = m.rankNo == null ? null : Number(m.rankNo);
        if (r != null && r > max) {
          max = r;
        }
      });
      list.forEach(m => {
        let r = m.rankNo == null ? null : Number(m.rankNo);
        if (!r) {
          max += 1;
          r = max;
        }
        this.$set(m, 'rankNo', r);
      });
      list.sort((a, b) => a.rankNo - b.rankNo);
      this.members = list;
      this.savedSignature = this.rankSignature();
      this.dragIndex = -1;
      this.dragOverIndex = -1;
    },
    onDragStart(index, event) {
      if (this.readonly) {
        return;
      }
      this.dragIndex = index;
      this.dragOverIndex = index;
      if (event && event.dataTransfer) {
        event.dataTransfer.effectAllowed = 'move';
        try {
          event.dataTransfer.setData('text/plain', String(index));
        } catch (e) {
          // 部分浏览器在 setData 为空时不允许拖拽，忽略即可
        }
        if (event.currentTarget && event.currentTarget.closest) {
          const rowEl = event.currentTarget.closest('.rank-row');
          if (rowEl) {
            event.dataTransfer.setDragImage(rowEl, 24, 16);
          }
        }
      }
    },
    onDragOver(index) {
      if (this.readonly || this.dragIndex < 0) {
        return;
      }
      this.dragOverIndex = index;
    },
    onDrop(index) {
      if (this.readonly || this.dragIndex < 0) {
        return;
      }
      const from = this.dragIndex;
      this.dragIndex = -1;
      this.dragOverIndex = -1;
      if (from === index) {
        return;
      }
      const list = this.members.slice();
      const moved = list.splice(from, 1)[0];
      list.splice(index, 0, moved);
      list.forEach((m, i) => {
        this.$set(m, 'rankNo', i + 1);
      });
      this.members = list;
    },
    onDragEnd() {
      this.dragIndex = -1;
      this.dragOverIndex = -1;
    },
    onRankInput(row, value) {
      const digits = String(value == null ? '' : value).replace(/[^\d]/g, '').slice(0, 3);
      this.$set(row, 'rankNo', digits === '' ? '' : Number(digits));
    },
    commitRank(row) {
      const total = this.members.length;
      let val = Number(row.rankNo);
      if (!val || val < 1) {
        val = 1;
      }
      if (val > total) {
        val = total;
      }
      this.$set(row, 'rankNo', val);
      // 按名次稳定排序（同名次保持原有先后，即并列），不强制唯一
      this.members.sort((a, b) => a.rankNo - b.rankNo);
    },
    resetRanks() {
      this.loadOverview();
    },
    saveRanks() {
      const total = this.members.length;
      const items = [];
      for (let i = 0; i < total; i++) {
        const row = this.members[i];
        const rank = Number(row.rankNo);
        if (!Number.isInteger(rank) || rank < 1 || rank > total) {
          this.$message.warning('名次须为 1~' + total + ' 的整数');
          return;
        }
        items.push({ personId: row.personId, rankNo: rank });
      }
      this.rankSaving = true;
      saveEvaluationRank(Object.assign({}, this.periodParams(), { items: items }))
        .then(res => {
          if (res.code === CODE_SUCCESS) {
            this.$message.success('成员排名已保存，当前周期内按此顺序展示');
            this.savedSignature = this.rankSignature();
          } else {
            this.$message.error(res.msg || '排名保存失败');
          }
        })
        .catch(() => {})
        .then(() => {
          this.rankSaving = false;
        });
    },
    openEvaluation(row) {
      this.presetPerson = row;
      this.evalVisible = true;
      this.$nextTick(() => {
        if (this.$refs.evaluationDialog) this.$refs.evaluationDialog.prepare(row);
      });
    },
    onEvaluated() {
      this.loadOverview();
      if (this.tab === 'records') {
        this.reloadRecords();
      }
    }
  }
};
</script>

<style scoped>
.is-embedded .panel { padding: 0; border: none; border-radius: 0; background-color: transparent; }
.page-head { margin-bottom: var(--space-4); }
.page-head .page-title { margin-bottom: var(--space-1); }
.page-desc { margin: 0; font-size: var(--text-sm); line-height: var(--lh-sm); color: var(--color-neutral-500); }
.toolbar { display: flex; align-items: center; justify-content: space-between; flex-wrap: wrap; gap: var(--space-3); margin-bottom: var(--space-4); }
.filters { display: flex; align-items: center; flex-wrap: wrap; gap: var(--space-3); }
.rule-inline { max-width: 560px; font-size: var(--text-caption); color: var(--color-neutral-500); }
.summary-row { display: flex; gap: var(--space-3); margin-bottom: var(--space-4); }
.summary-card { flex: 1 1 0; display: flex; flex-direction: column; gap: var(--space-1); padding: var(--space-3) var(--space-4); background-color: var(--color-neutral-0); border: 1px solid var(--color-neutral-200); border-radius: var(--radius-md); }
.summary-label { font-size: var(--text-caption); color: var(--color-neutral-500); }
.summary-value { font-family: var(--font-num); font-variant-numeric: tabular-nums; font-size: var(--text-h4); font-weight: 600; line-height: var(--lh-h4); color: var(--color-neutral-900); }
.summary-value i { margin-left: 3px; font-style: normal; font-size: var(--text-caption); font-weight: 400; color: var(--color-neutral-500); }
.summary-value--text { font-size: var(--text-body); font-family: inherit; }
.summary-value--ok { color: var(--color-success); }
.summary-value--warn { color: var(--color-warning); }
.filter-row { display: flex; align-items: center; flex-wrap: wrap; gap: var(--space-3); margin-bottom: var(--space-4); }
.error-bar { display: flex; justify-content: space-between; margin-bottom: var(--space-3); padding: var(--space-2) var(--space-4); color: var(--color-danger); background-color: var(--color-danger-bg); border: 1px solid var(--color-danger-border); border-radius: var(--radius-md); font-size: var(--text-sm); }
.member-cell { display: flex; align-items: center; gap: var(--space-2); }
.member-avatar { display: inline-flex; align-items: center; justify-content: center; width: 28px; height: 28px; flex: 0 0 28px; border-radius: 50%; background-color: var(--color-primary-50); color: var(--color-primary-700); font-size: var(--text-caption); font-weight: 600; }
.member-name { font-size: var(--text-sm); color: var(--color-neutral-800); }
.pending-tag { display: inline-flex; align-items: center; height: 20px; padding: 0 8px; border-radius: var(--radius-full); background-color: var(--color-warning-bg); color: var(--color-warning); font-size: var(--text-caption); }
.num { font-family: var(--font-num); font-variant-numeric: tabular-nums; font-size: var(--text-sm); }
.contribution { font-family: var(--font-num); font-variant-numeric: tabular-nums; font-weight: 600; color: var(--color-primary-700); }
.table-empty { padding: var(--space-6); text-align: center; font-size: var(--text-sm); color: var(--color-neutral-500); }
.table-foot { margin: var(--space-3) 0 0; font-size: var(--text-caption); color: var(--color-neutral-500); }
.pager { display: flex; justify-content: flex-end; margin-top: var(--space-4); }
.muted-text { color: var(--color-neutral-400); }
.op-btn { padding: 0; }

.rank-toolbar { display: flex; align-items: center; justify-content: space-between; flex-wrap: wrap; gap: var(--space-3); margin-bottom: var(--space-3); }
.rank-hint { flex: 1 1 320px; font-size: var(--text-caption); line-height: var(--lh-caption); color: var(--color-neutral-500); }
.rank-actions { display: flex; align-items: center; gap: var(--space-2); flex: 0 0 auto; }
.rank-actions .el-button + .el-button { margin-left: 0; }
.rank-dirty { font-size: var(--text-caption); color: var(--color-warning); }
.rank-table { overflow-x: auto; border: 1px solid var(--color-neutral-200); border-radius: var(--radius-md); }
.rank-head,
.rank-row { display: grid; grid-template-columns: 84px minmax(90px, 1fr) 90px minmax(132px, 1.05fr) 96px 92px minmax(110px, 1.2fr) 84px; align-items: center; column-gap: var(--space-2); min-width: 880px; padding: 0 var(--space-3); }
.rank-head { min-height: 40px; padding-top: var(--space-2); padding-bottom: var(--space-2); background-color: var(--color-neutral-50); border-bottom: 1px solid var(--color-neutral-200); font-size: var(--text-caption); font-weight: 600; line-height: 1.3; color: var(--color-neutral-600); }
.rank-row { min-height: 46px; padding-top: var(--space-2); padding-bottom: var(--space-2); border-bottom: 1px solid var(--color-neutral-100); background-color: var(--color-neutral-0); transition: background-color var(--duration-fast) var(--ease-standard); }
.rank-row:last-child { border-bottom: none; }
.rank-row:hover { background-color: var(--color-neutral-50); }
.rank-row.is-dragging { opacity: 0.45; }
.rank-row.is-over { box-shadow: inset 0 2px 0 0 var(--color-primary-500); background-color: var(--color-primary-50); }
.rank-row.is-self { background-color: var(--color-neutral-50); }
.rank-loading { padding: var(--space-6); text-align: center; font-size: var(--text-sm); color: var(--color-neutral-500); }
.col-rank { display: inline-flex; align-items: center; gap: var(--space-1); }
.drag-handle { display: inline-flex; align-items: center; justify-content: center; width: 20px; height: 24px; cursor: grab; color: var(--color-neutral-400); }
.drag-handle:hover { color: var(--color-primary-500); }
.drag-handle:active { cursor: grabbing; }
.rank-input { width: 54px; }
.rank-input >>> .el-input__inner { padding: 0 4px; text-align: center; font-weight: 600; color: var(--color-primary-700); }
.rank-badge { display: inline-flex; align-items: center; justify-content: center; min-width: 28px; height: 24px; padding: 0 8px; border-radius: var(--radius-full); background-color: var(--color-primary-50); color: var(--color-primary-700); font-family: var(--font-num); font-variant-numeric: tabular-nums; font-size: var(--text-sm); font-weight: 600; }
.col-remark { min-width: 0; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; font-size: var(--text-sm); color: var(--color-neutral-700); }
.col-time, .col-evaluator, .col-op { font-size: var(--text-sm); color: var(--color-neutral-700); }
.col-score { display: inline-flex; align-items: center; }
</style>
