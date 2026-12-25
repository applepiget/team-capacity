<template>
  <div class="page">
    <div class="page-head">
      <h2 class="page-title">条线排名</h2>
      <p class="page-desc">按年度 / 季度 / 月度查看各评价维度的参评成员排名、规则摘要与贡献度口径；历史周期只读。</p>
    </div>

    <div class="toolbar">
      <div class="filters">
        <line-period-bar
          :year="year"
          :period-type="periodType"
          :period-no="periodNo"
          :years="years"
          @change="onPeriodChange"
        />
        <el-tag v-if="readonly" type="warning" size="small">历史周期只读</el-tag>
        <span v-if="setting" class="rule-inline">{{ setting.dimensionRuleSummary }}</span>
      </div>
      <div class="toolbar-actions">
        <el-button v-if="canViewRecords" @click="goRecords">记录中心</el-button>
        <el-button v-if="canManage" @click="$router.push('/line/settings')">条线设置</el-button>
      </div>
    </div>

    <div v-if="loadError" class="error-bar">
      <span>{{ loadError }}</span>
      <el-button type="text" @click="load">重试</el-button>
    </div>

    <div v-loading="loading" class="line-layout">
      <div class="panel line-side">
        <div v-if="!lines.length && !loading" class="side-empty">暂无有效条线，请联系系统管理员维护</div>
        <div
          v-for="line in lines"
          :key="line.lineId"
          class="line-item"
          :class="{ 'is-active': line.lineId === selectedLineId }"
          @click="selectLine(line.lineId)"
        >
          <div class="line-item-top">
            <span class="line-item-name">{{ line.lineName }}</span>
            <span v-if="line.deleted" class="mini-tag mini-tag--off">已删除</span>
          </div>
          <div class="line-item-sub">
            <span :class="leaderClass(line)">{{ line.leaderStateText || line.leaderName || '待分配负责人' }}</span>
            <span class="sub-sep">·</span>
            <span>参评 {{ line.participantCount }} 人</span>
          </div>
        </div>
        <template v-if="canAccessEvaluation">
          <div class="side-divider"></div>
          <div
            class="line-item line-item--eval"
            :class="{ 'is-active': activeView === 'evaluation' }"
            @click="selectEvaluation"
          >
            <div class="line-item-top">
              <span class="line-item-name">主观评价</span>
              <span class="mini-tag mini-tag--eval">评价</span>
            </div>
            <div class="line-item-sub">对参评成员提交主观评分 · 查看评价记录</div>
          </div>
        </template>
        <el-button v-if="canManage" class="side-add" size="small" @click="$router.push('/line/settings')">
          前往条线设置
        </el-button>
      </div>

      <div class="panel line-main">
        <line-evaluation
          v-if="activeView === 'evaluation'"
          embedded
          :year="year"
          :period-type="periodType"
          :period-no="periodNo"
        />
        <template v-else-if="selected">
          <div class="main-head">
            <div class="main-title-row">
              <span class="main-title">{{ selected.lineName }}</span>
              <span v-if="selected.deleted" class="mini-tag mini-tag--off">已删除</span>
              <el-tag v-if="selected.lineLeader" size="small" type="info">我是本条线负责人</el-tag>
            </div>
            <div class="meta-row">
              <span v-if="periodLabel" class="period-chip">{{ periodLabel }}</span>
              <span :class="leaderClass(selected)">{{ selected.leaderStateText }}</span>
              <span class="sub-sep">·</span>
              <span>参评 {{ selected.participantCount }} 人</span>
              <span class="sub-sep">·</span>
              <span>维度积分合计 <b class="signed">{{ fmtScore(selected.totalScore) }}</b></span>
            </div>
            <p v-if="selected.description" class="desc-row">{{ selected.description }}</p>
            <p v-if="setting" class="desc-row muted">规则摘要：{{ setting.dimensionRuleSummary }}</p>
          </div>

          <!-- 绩效指标与积分规则：全员可见，仅作展示与人工加减分参考 -->
          <div v-if="hasPerf" class="perf-panel">
            <div class="perf-head">
              <span class="perf-title">绩效指标与积分规则</span>
              <span class="perf-sub">仅作展示与人工加减分参考，不自动计分</span>
            </div>
            <div class="perf-grid">
              <div class="perf-col">
                <div class="perf-col-title">
                  <app-icon name="flag" :size="16" />
                  <span>绩效指标</span>
                </div>
                <div v-if="perf.indicators && perf.indicators.length" class="perf-list">
                  <div v-for="(item, idx) in perf.indicators" :key="'pi' + idx" class="perf-item">
                    <div class="perf-item-head">
                      <span class="perf-no">{{ idx + 1 }}</span>
                      <span class="perf-name">{{ item.indicatorName }}</span>
                      <span v-if="item.targetText" class="perf-target">{{ item.targetText }}</span>
                    </div>
                    <p v-if="item.description" class="perf-desc">{{ item.description }}</p>
                  </div>
                </div>
                <div v-else class="perf-empty">暂未配置绩效指标</div>
              </div>
              <div class="perf-col">
                <div class="perf-col-title">
                  <app-icon name="info" :size="16" />
                  <span>积分规则</span>
                </div>
                <div v-if="perf.rules && perf.rules.length" class="perf-list">
                  <div v-for="(item, idx) in perf.rules" :key="'pr' + idx" class="perf-item">
                    <div class="perf-item-head">
                      <span class="perf-no">{{ idx + 1 }}</span>
                      <span class="perf-name">{{ item.ruleName }}</span>
                    </div>
                    <p class="perf-desc">{{ item.ruleDesc }}</p>
                  </div>
                </div>
                <div v-else class="perf-empty">暂未配置积分规则</div>
              </div>
            </div>
          </div>
          <div v-else-if="canManage" class="perf-hint">
            <span>本条线尚未配置绩效指标与积分规则，成员暂时看不到条线介绍。</span>
            <el-button type="text" @click="$router.push('/line/settings')">前往条线设置</el-button>
          </div>

          <div v-if="readonly" class="notice-bar">当前为历史周期，仅可查看排名；加减分请在当前周期操作。</div>
          <template v-else>
            <div v-if="selected.canScore" class="score-callout">
              <div class="score-callout-text">
                <span class="score-callout-title">本条线加减分</span>
                <span class="score-callout-desc">{{ canFull ? '系统管理员 / 团队负责人可就任意有效条线为参评成员加减分，也可在下方成员行直接点击「加分 / 减分」' : '可在本人负责且有效的条线内为参评成员加减分，也可在下方成员行直接点击操作' }}</span>
              </div>
              <div class="score-callout-actions">
                <el-button icon="el-icon-plus" class="btn-score-add" @click="openScore(1)">加分</el-button>
                <el-button icon="el-icon-minus" class="btn-score-deduct" @click="openScore(2)">减分</el-button>
              </div>
            </div>
            <div v-else-if="selected.leaderState === 'UNASSIGNED'" class="notice-bar">
              本条线待分配负责人，暂无法加减分；请联系系统管理员分配。
            </div>
            <div v-else-if="selected.leaderState === 'UNAVAILABLE'" class="notice-bar notice-bar--warn">
              负责人不可用（请假/离场/团队负责人），请重新分配。
            </div>
          </template>

          <el-table :data="selected.rows" border class="rank-table" :row-class-name="rowClassName">
            <template slot="empty">
              <div class="table-empty">当前周期暂无参评成员</div>
            </template>
            <el-table-column label="名次" width="88" align="center">
              <template slot-scope="scope">
                <span class="rank-badge" :class="{ 'rank-badge--top': scope.row.rank <= 3 }">{{ scope.row.rank }}</span>
              </template>
            </el-table-column>
            <el-table-column label="成员" min-width="140">
              <template slot-scope="scope">
                <span class="person-name" :class="{ 'is-self': isSelf(scope.row) }">{{ scope.row.personName }}</span>
                <span v-if="isSelf(scope.row)" class="mini-tag mini-tag--self">我</span>
                <span v-if="scope.row.lineLeader" class="mini-tag mini-tag--leader">负责人</span>
              </template>
            </el-table-column>
            <el-table-column label="条线积分" min-width="120">
              <template slot-scope="scope">
                <span class="signed" :class="scoreClass(scope.row.score)">{{ fmtScore(scope.row.score) }}</span>
              </template>
            </el-table-column>
            <el-table-column label="最近有效加减分时间" min-width="180">
              <template slot-scope="scope">
                <span v-if="scope.row.recentRecordTime" class="num">{{ scope.row.recentRecordTime }}</span>
                <span v-else class="muted-text">—</span>
              </template>
            </el-table-column>
            <el-table-column v-if="canViewRecords || canRowScore" label="操作" :width="rowOpWidth" align="left">
              <template slot-scope="scope">
                <div class="row-ops">
                  <template v-if="canRowScore">
                    <el-button type="text" class="op-btn op-add" @click="openScoreFor(1, scope.row)">加分</el-button>
                    <el-button v-if="!isSelf(scope.row)" type="text" class="op-btn op-deduct" @click="openScoreFor(2, scope.row)">减分</el-button>
                  </template>
                  <el-button v-if="canViewRecords" type="text" class="op-btn" @click="goRecords(scope.row.personId)">查看记录</el-button>
                </div>
              </template>
            </el-table-column>
          </el-table>
          <p class="table-foot">共 {{ selected.rows.length }} 名参评成员，0 分与负分成员同样在榜。</p>
        </template>
        <div v-else-if="!loading" class="main-empty">
          <p>当前周期没有可展示的条线排名。</p>
          <el-button v-if="canManage" size="small" type="primary" @click="$router.push('/line/settings')">
            前往条线设置
          </el-button>
        </div>
      </div>
    </div>

    <score-dialog
      ref="scoreDialog"
      :visible.sync="scoreVisible"
      :lines="scoreLines"
      :participants="participants"
      :preset-line-id="selectedLineId"
      :preset-direction="presetDirection"
      :preset-member-id="presetMemberId"
      @success="load"
    />
  </div>
</template>

<script>
import { CODE_SUCCESS, PERM, ROLE_MANAGER, ROLE_TEAM_LEADER } from '@/constants';
import { getLineOverview } from '@/api/lineApi';
import ScoreDialog from '@/components/line/ScoreDialog.vue';
import LinePeriodBar from '@/components/line/LinePeriodBar.vue';
import LineEvaluation from '@/views/line/LineEvaluation.vue';

/**
 * 条线排名（P-01）：左侧维度列表，右侧所选维度全部参评成员排名；按身份显示加减分入口。
 */
export default {
  name: 'LineOverview',
  components: { ScoreDialog, LinePeriodBar, LineEvaluation },
  data() {
    return {
      loading: false,
      loadError: '',
      year: null,
      periodType: 'YEAR',
      periodNo: null,
      years: [],
      data: null,
      selectedLineId: '',
      // 右侧视图：line=所选条线排名；evaluation=主观评价（仅管理员/团队负责人可见）
      activeView: 'line',
      scoreVisible: false,
      presetDirection: 1,
      presetMemberId: ''
    };
  },
  computed: {
    userInfo() {
      return this.$store.getters.userInfo || {};
    },
    setting() {
      return this.data ? this.data.setting : null;
    },
    lines() {
      return this.data ? this.data.lines || [] : [];
    },
    participants() {
      return this.data ? this.data.participants || [] : [];
    },
    selected() {
      return this.data ? this.data.selectedLine : null;
    },
    readonly() {
      return this.data ? !!this.data.readonly : false;
    },
    periodLabel() {
      return this.data ? this.data.periodLabel || '' : '';
    },
    canManage() {
      return this.$store.getters.hasPermission(PERM.LINE_MANAGE);
    },
    canFull() {
      return this.$store.getters.hasRole(ROLE_MANAGER) || this.$store.getters.hasRole(ROLE_TEAM_LEADER);
    },
    canViewRecords() {
      return this.$store.getters.hasPermission(PERM.LINE_RECORD_VIEW);
    },
    /** 主观评价入口：与后端同口径，需 line:evaluate 且为系统管理员或团队负责人（团队成员不可见） */
    canAccessEvaluation() {
      return this.$store.getters.hasPermission(PERM.LINE_EVALUATE)
        && (this.$store.getters.hasRole(ROLE_MANAGER) || this.$store.getters.hasRole(ROLE_TEAM_LEADER));
    },
    /** 当前周期且当前登录人可对所选条线加减分（与后端 selectedLine.canScore 一致） */
    canRowScore() {
      return !this.readonly && !!this.selected && !!this.selected.canScore;
    },
    perf() {
      return this.selected && this.selected.perf ? this.selected.perf : null;
    },
    hasPerf() {
      return !!(this.perf && ((this.perf.indicators || []).length || (this.perf.rules || []).length));
    },
    rowOpWidth() {
      if (this.canRowScore && this.canViewRecords) {
        return 196;
      }
      if (this.canRowScore) {
        return 118;
      }
      return 100;
    },
    scoreLines() {
      // 管理员/团队负责人可就任意有效条线加减分；其余仅本人负责的有效维度
      if (this.canFull) {
        return this.lines.filter(line => !line.deleted);
      }
      return this.lines.filter(line => !line.deleted && line.leaderState === 'OK' && this.isMine(line));
    }
  },
  created() {
    if (this.$route.query.year) {
      this.year = Number(this.$route.query.year);
    }
    if (this.$route.query.periodType) {
      this.periodType = this.$route.query.periodType;
    }
    if (this.$route.query.periodNo) {
      this.periodNo = Number(this.$route.query.periodNo);
    }
    if (this.$route.query.view === 'evaluation' && this.canAccessEvaluation) {
      this.activeView = 'evaluation';
    }
    this.load();
  },
  methods: {
    isMine(line) {
      return !!this.userInfo.personId && line.leaderPersonId === this.userInfo.personId;
    },
    isSelf(row) {
      return !!this.userInfo.personId && !!row && row.personId === this.userInfo.personId;
    },
    /** 本人所在行整行淡主色高亮 */
    rowClassName({ row }) {
      return this.isSelf(row) ? 'is-self-row' : '';
    },
    leaderClass(line) {
      if (line.leaderState === 'UNAVAILABLE') {
        return 'leader-bad';
      }
      if (line.leaderState === 'UNASSIGNED') {
        return 'muted-text';
      }
      return 'leader-ok';
    },
    fmtScore(value) {
      const num = Number(value == null ? 0 : value);
      return (num > 0 ? '+' : '') + num.toFixed(2);
    },
    scoreClass(value) {
      const num = Number(value == null ? 0 : value);
      if (num > 0) return 'score-pos';
      if (num < 0) return 'score-neg';
      return 'score-zero';
    },
    onPeriodChange(payload) {
      this.year = payload.year;
      this.periodType = payload.periodType;
      this.periodNo = payload.periodNo;
      // 主观评价视图由子组件监听 props 自行重载，避免重复请求
      if (this.activeView !== 'evaluation') {
        this.load();
      }
    },
    load() {
      this.loading = true;
      this.loadError = '';
      const params = { periodType: this.periodType };
      if (this.year) params.year = this.year;
      if (this.periodType !== 'YEAR' && this.periodNo) params.periodNo = this.periodNo;
      if (this.selectedLineId) params.lineId = this.selectedLineId;
      getLineOverview(params)
        .then(res => {
          if (res.code === CODE_SUCCESS) {
            this.data = res.data;
            this.year = res.data.year;
            this.periodType = res.data.periodType || 'YEAR';
            this.periodNo = res.data.periodNo == null ? null : res.data.periodNo;
            this.years = (res.data.setting && res.data.setting.availableYears) || [this.year];
            if (!this.selectedLineId && res.data.selectedLine) {
              this.selectedLineId = res.data.selectedLine.lineId;
            }
          } else {
            this.loadError = res.msg || '条线排名加载失败';
          }
        })
        .catch(err => {
          this.loadError = (err && err.message) || '条线排名加载失败';
        })
        .then(() => {
          this.loading = false;
        });
    },
    selectLine(lineId) {
      this.activeView = 'line';
      this.selectedLineId = lineId;
      this.load();
    },
    selectEvaluation() {
      this.activeView = 'evaluation';
    },
    openScore(direction) {
      this.presetDirection = direction;
      this.presetMemberId = '';
      this.scoreVisible = true;
      this.$nextTick(() => {
        if (this.$refs.scoreDialog) this.$refs.scoreDialog.prepare();
      });
    },
    openScoreFor(direction, row) {
      this.presetDirection = direction;
      this.presetMemberId = row.personId;
      this.scoreVisible = true;
      this.$nextTick(() => {
        if (this.$refs.scoreDialog) this.$refs.scoreDialog.prepare();
      });
    },
    goRecords(personId) {
      const query = { year: this.year, tab: 'score' };
      if (this.selectedLineId) query.lineId = this.selectedLineId;
      if (personId) query.member = personId;
      this.$router.push({ path: '/line/records', query });
    },
    // 综合排名页由本页顶部入口暂不直连；菜单可切换
    openContribution() {
      this.$router.push({ path: '/line/contribution', query: { year: this.year } });
    }
  }
};
</script>

<style scoped>
.page-head { margin-bottom: var(--space-4); }
.page-head .page-title { margin-bottom: var(--space-1); }
.page-desc { margin: 0; font-size: var(--text-sm); line-height: var(--lh-sm); color: var(--color-neutral-500); }
.toolbar { display: flex; align-items: center; justify-content: space-between; flex-wrap: wrap; gap: var(--space-3); margin-bottom: var(--space-4); }
.filters { display: flex; align-items: center; flex-wrap: wrap; gap: var(--space-3); }
.filter-label { font-size: var(--text-sm); color: var(--color-neutral-500); }
.rule-inline { max-width: 620px; font-size: var(--text-caption); color: var(--color-neutral-500); }
.toolbar-actions { display: flex; gap: var(--space-3); }
.error-bar { display: flex; align-items: center; justify-content: space-between; margin-bottom: var(--space-3); padding: var(--space-2) var(--space-4); color: var(--color-danger); background-color: var(--color-danger-bg); border: 1px solid var(--color-danger-border); border-radius: var(--radius-md); font-size: var(--text-sm); }
.line-layout { display: flex; align-items: stretch; gap: var(--space-4); }
.line-side { flex: 0 0 260px; align-self: stretch; }
.line-main { flex: 1 1 auto; min-width: 0; }
.side-empty { padding: var(--space-6) var(--space-2); font-size: var(--text-sm); color: var(--color-neutral-500); text-align: center; }
.line-item { padding: var(--space-3); border: 1px solid var(--color-neutral-200); border-radius: var(--radius-md); cursor: pointer; transition: background-color var(--duration-fast) var(--ease-standard); }
.line-item + .line-item { margin-top: var(--space-2); }
.line-item:hover { background-color: var(--color-neutral-50); }
.line-item.is-active { background-color: var(--color-primary-50); border-color: var(--color-primary-200); }
.line-item-top { display: flex; align-items: center; justify-content: space-between; gap: var(--space-2); }
.line-item-name { font-size: var(--text-sm); font-weight: 600; color: var(--color-neutral-900); }
.line-item-sub { margin-top: var(--space-1); font-size: var(--text-caption); line-height: var(--lh-caption); color: var(--color-neutral-500); }
.sub-sep { margin: 0 var(--space-1); color: var(--color-neutral-300); }
.leader-ok { color: var(--color-success); }
.leader-bad { color: var(--color-danger); }
.side-add { width: 100%; margin-top: var(--space-4); }
.side-divider { height: 1px; margin: var(--space-3) 0; background-color: var(--color-neutral-200); }
.line-item--eval .line-item-name { color: var(--color-primary-700); }
.mini-tag--eval { color: var(--color-primary-700); background-color: var(--color-primary-50); }
.main-head { padding-bottom: var(--space-3); border-bottom: 1px solid var(--color-neutral-200); }
.main-title-row { display: flex; align-items: center; gap: var(--space-2); }
.main-title { font-size: var(--text-h4); font-weight: 600; line-height: var(--lh-h4); color: var(--color-neutral-900); }
.meta-row { display: flex; align-items: center; flex-wrap: wrap; gap: var(--space-1); margin-top: var(--space-2); font-size: var(--text-sm); color: var(--color-neutral-600); }
.meta-row .sub-sep { margin: 0 var(--space-1); color: var(--color-neutral-300); }
.period-chip { display: inline-flex; align-items: center; height: 20px; padding: 0 8px; margin-right: var(--space-1); border-radius: var(--radius-full); background-color: var(--color-primary-50); color: var(--color-primary-700); font-size: var(--text-caption); font-weight: 600; }
.desc-row { margin: var(--space-2) 0 0; font-size: var(--text-sm); line-height: var(--lh-sm); color: var(--color-neutral-600); }
.desc-row.muted { color: var(--color-neutral-500); }
.score-callout {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: var(--space-4);
  margin: var(--space-3) 0;
  padding: var(--space-3) var(--space-4);
  background-color: var(--color-primary-50);
  border: 1px solid var(--color-primary-200);
  border-left: 3px solid var(--color-primary-500);
  border-radius: var(--radius-md);
}
.score-callout-text { display: flex; flex-direction: column; gap: 2px; min-width: 0; }
.score-callout-title { font-size: var(--text-body); font-weight: 600; color: var(--color-primary-700); }
.score-callout-desc { font-size: var(--text-caption); line-height: var(--lh-caption); color: var(--color-neutral-600); }
.score-callout-actions { display: flex; align-items: center; gap: var(--space-2); flex: 0 0 auto; }
.score-callout-actions .el-button + .el-button { margin-left: 0; }
.score-callout-actions .el-button { min-width: 82px; font-weight: 600; }
.btn-score-add { background-color: var(--color-success); border-color: var(--color-success); color: var(--color-neutral-0); }
.btn-score-add:hover,
.btn-score-add:focus { background-color: var(--color-success); border-color: var(--color-success); color: var(--color-neutral-0); opacity: 0.9; }
.btn-score-add:active { background-color: var(--color-success); border-color: var(--color-success); color: var(--color-neutral-0); opacity: 0.82; }
.btn-score-deduct { background-color: var(--color-danger); border-color: var(--color-danger); color: var(--color-neutral-0); }
.btn-score-deduct:hover,
.btn-score-deduct:focus { background-color: var(--color-danger-hover); border-color: var(--color-danger-hover); color: var(--color-neutral-0); }
.btn-score-deduct:active { background-color: var(--color-danger-active); border-color: var(--color-danger-active); color: var(--color-neutral-0); }
.notice-bar { margin: var(--space-3) 0; padding: var(--space-2) var(--space-3); font-size: var(--text-sm); color: var(--color-neutral-600); background-color: var(--color-neutral-50); border: 1px solid var(--color-neutral-200); border-radius: var(--radius-md); }
.notice-bar--warn { color: var(--color-warning); background-color: var(--color-warning-bg); border-color: var(--color-warning-border); }
.rank-badge { display: inline-flex; align-items: center; justify-content: center; min-width: 28px; height: 24px; padding: 0 6px; border-radius: var(--radius-full); background-color: var(--color-neutral-100); color: var(--color-neutral-600); font-size: var(--text-sm); font-weight: 600; }
.rank-badge--top { background-color: var(--color-primary-50); color: var(--color-primary-700); }
.person-name { font-size: var(--text-sm); color: var(--color-neutral-800); }
.person-name.is-self { color: var(--color-primary-700); font-weight: 700; }
.mini-tag { display: inline-flex; align-items: center; height: 18px; padding: 0 6px; margin-left: var(--space-1); border-radius: var(--radius-sm); font-size: var(--text-caption); line-height: 18px; }
.mini-tag--self { color: var(--color-neutral-0); background-color: var(--color-primary-500); font-weight: 600; }
.rank-table >>> .el-table__body tr.is-self-row td { background-color: var(--color-primary-50); }
.rank-table >>> .el-table__body tr.is-self-row:hover td { background-color: var(--color-primary-100); }
.mini-tag--off { color: var(--color-neutral-500); background-color: var(--color-neutral-100); }
.mini-tag--leader { color: var(--color-info); background-color: var(--color-info-bg); }
.signed { font-variant-numeric: tabular-nums; font-weight: 600; }
.score-pos { color: var(--color-success); }
.score-neg { color: var(--color-danger); }
.score-zero { color: var(--color-neutral-500); }
.table-empty { padding: var(--space-6); font-size: var(--text-sm); color: var(--color-neutral-500); }
.table-foot { margin: var(--space-3) 0 0; font-size: var(--text-caption); color: var(--color-neutral-500); }
.main-empty { padding: var(--space-10) var(--space-4); text-align: center; color: var(--color-neutral-500); font-size: var(--text-sm); }
.op-btn { padding: 0; }
.row-ops { display: flex; align-items: center; gap: 4px; white-space: nowrap; }
.row-ops .el-button + .el-button { margin-left: 0; }
.op-add { color: var(--color-success); font-weight: 600; }
.op-add:hover,
.op-add:focus { color: var(--color-success); background-color: var(--color-success-bg); border-color: transparent; }
.op-deduct { color: var(--color-danger); font-weight: 600; }
.op-deduct:hover,
.op-deduct:focus { color: var(--color-danger); background-color: var(--color-danger-bg); border-color: transparent; }
.muted-text { color: var(--color-neutral-400); }
.perf-panel { margin: var(--space-3) 0; padding: var(--space-3) var(--space-4); background-color: var(--color-neutral-50); border: 1px solid var(--color-neutral-200); border-radius: var(--radius-md); }
.perf-head { display: flex; align-items: baseline; justify-content: space-between; gap: var(--space-3); margin-bottom: var(--space-2); }
.perf-title { font-size: var(--text-sm); font-weight: 600; color: var(--color-neutral-900); }
.perf-sub { font-size: var(--text-caption); color: var(--color-neutral-500); }
.perf-grid { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: var(--space-4); }
.perf-col { min-width: 0; }
.perf-col-title { display: flex; align-items: center; gap: var(--space-1); margin-bottom: var(--space-2); font-size: var(--text-caption); font-weight: 600; color: var(--color-primary-700); }
.perf-list { display: flex; flex-direction: column; gap: var(--space-2); }
.perf-item { padding: var(--space-2) var(--space-3); background-color: var(--color-neutral-0); border: 1px solid var(--color-neutral-200); border-radius: var(--radius-sm); }
.perf-item-head { display: flex; align-items: center; flex-wrap: wrap; gap: var(--space-2); }
.perf-no { display: inline-flex; align-items: center; justify-content: center; width: 18px; height: 18px; flex: 0 0 18px; border-radius: var(--radius-full); background-color: var(--color-primary-50); color: var(--color-primary-700); font-size: var(--text-caption); font-weight: 600; }
.perf-name { font-size: var(--text-sm); font-weight: 600; color: var(--color-neutral-900); }
.perf-target { display: inline-flex; align-items: center; height: 20px; padding: 0 8px; border-radius: var(--radius-full); background-color: var(--color-success-bg); color: var(--color-success); font-size: var(--text-caption); font-weight: 600; }
.perf-desc { margin: var(--space-1) 0 0; font-size: var(--text-caption); line-height: var(--lh-caption); color: var(--color-neutral-600); }
.perf-empty { padding: var(--space-3); font-size: var(--text-caption); color: var(--color-neutral-400); text-align: center; background-color: var(--color-neutral-0); border: 1px dashed var(--color-neutral-300); border-radius: var(--radius-sm); }
.perf-hint { display: flex; align-items: center; justify-content: space-between; gap: var(--space-3); margin: var(--space-3) 0; padding: var(--space-2) var(--space-3); font-size: var(--text-caption); color: var(--color-neutral-500); background-color: var(--color-neutral-50); border: 1px dashed var(--color-neutral-300); border-radius: var(--radius-md); }
@media (max-width: 1100px) {
  .perf-grid { grid-template-columns: 1fr; }
}
</style>
