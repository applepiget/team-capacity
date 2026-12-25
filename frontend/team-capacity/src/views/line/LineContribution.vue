<template>
  <div class="page">
    <div class="page-head">
      <h2 class="page-title">综合排名</h2>
      <p class="page-desc">{{ pageDesc }}</p>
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
      </div>
      <el-button @click="$router.push('/line')">返回条线排名</el-button>
    </div>

    <div v-if="loadError" class="error-bar">
      <span>{{ loadError }}</span><el-button type="text" @click="load">重试</el-button>
    </div>

    <div v-loading="loading" class="panel">
      <div v-if="formulaText" class="formula-card">
        <div class="formula-head">
          <span class="formula-title">{{ periodLabel }} · 计算口径</span>
          <div v-if="setting" class="formula-chips">
            <span class="chip chip--mode">口径：{{ isPointMode ? '加权分数' : '加权名次' }}</span>
            <span class="chip">{{ isPointMode ? '主观得分权重' : '主观名次权重' }} <b>{{ setting.subjectiveWeight }}%</b></span>
            <span class="chip">{{ isPointMode ? '条线得分权重' : '条线名次权重' }} <b>{{ setting.objectiveWeight }}%</b></span>
          </div>
        </div>
        <div class="formula-text">{{ formulaText }}</div>
        <div class="formula-text muted">{{ ruleSummary }}</div>
      </div>

      <el-table :data="rows" border class="rank-table">
        <template slot="empty"><div class="table-empty">当前周期暂无可计算综合指数的成员（请先在主观评价中完成排名）</div></template>
        <el-table-column label="综合名次" width="132" align="left">
          <template slot-scope="scope">
            <span class="rank-tag" :class="rankTier(scope.row.rank)">
              <span class="rank-tag-text">第 <b>{{ scope.row.rank }}</b> 名</span>
              <i v-if="isCompositeTie(scope.row.rank)" class="rank-tie">并列</i>
            </span>
          </template>
        </el-table-column>
        <el-table-column label="成员" min-width="130" align="left">
          <template slot-scope="scope">
            <div class="person-cell">
              <span class="avatar">{{ initial(scope.row.personName) }}</span>
              <span class="person-name">{{ scope.row.personName }}</span>
              <span v-if="scope.row.lineLeader" class="mini-tag mini-tag--leader">负责人</span>
            </div>
          </template>
        </el-table-column>
        <el-table-column :label="isPointMode ? '主观得分' : '主观名次'" width="132" align="left">
          <template slot-scope="scope">
            <template v-if="isPointMode">
              <span v-if="hasRank(scope.row.subjectiveRank)" class="score-cell" :title="'主观名次第 ' + scope.row.subjectiveRank + ' 名'">
                <b class="point-val">{{ fixed2(scope.row.subjectivePoints) }}</b>
                <i class="score-sub">第 {{ scope.row.subjectiveRank }} 名</i>
                <span v-if="isSubjectiveTie(scope.row.subjectiveRank)" class="rank-tie rank-tie--inline">并列</span>
              </span>
              <span v-else class="muted-text">—</span>
            </template>
            <template v-else>
              <span
                v-if="hasRank(scope.row.subjectiveRank)"
                class="rank-tag rank-tag--sm rank-tag--sub"
                :class="rankTier(scope.row.subjectiveRank)"
              >
                <span class="rank-tag-text">第 <b>{{ scope.row.subjectiveRank }}</b> 名</span>
                <i v-if="isSubjectiveTie(scope.row.subjectiveRank)" class="rank-tie">并列</i>
              </span>
              <span v-else class="muted-text">—</span>
            </template>
          </template>
        </el-table-column>
        <el-table-column :label="isPointMode ? '条线平均得分' : '条线平均名次'" width="124" align="left">
          <template slot-scope="scope">
            <span v-if="isPointMode" class="score-cell" :title="'条线平均名次 ' + fixed2(scope.row.lineAvgRank)">
              <b class="point-val">{{ fixed2(scope.row.lineAvgPoints) }}</b>
              <i class="score-sub">{{ fixed2(scope.row.lineAvgRank) }} 名</i>
            </span>
            <span v-else class="avg-rank"><span class="num">{{ fixed2(scope.row.lineAvgRank) }}</span><span class="avg-rank-unit">名</span></span>
          </template>
        </el-table-column>
        <el-table-column :label="isPointMode ? '综合得分' : '综合指数'" width="100" align="left">
          <template slot-scope="scope">
            <span v-if="isPointMode" class="contribution" :title="'综合指数 ' + fixed2(scope.row.compositeIndex)">{{ fixed2(scope.row.compositePoints) }}</span>
            <span v-else class="contribution" :title="'综合得分 ' + fixed2(scope.row.compositePoints)">{{ fixed2(scope.row.compositeIndex) }}</span>
          </template>
        </el-table-column>
        <el-table-column :label="isPointMode ? '各条线名次 / 得分' : '各条线名次'" min-width="260" align="left">
          <template slot-scope="scope">
            <div class="breakdown" :class="{ 'is-point-mode': isPointMode }">
              <span
                v-for="item in scope.row.breakdown"
                :key="item.lineId"
                class="breakdown-item"
                :title="'该条线积分 ' + fmtScore(item.score) + ' · 第 ' + item.rank + ' 名 · ' + item.points + ' 分' + (item.hasSelfAdd ? '（含本人加分）' : '')"
              >
                <span class="breakdown-name">{{ item.lineName }}</span>
                <span v-if="isPointMode" class="line-points">{{ item.points }} 分</span>
                <b v-else class="line-rank">第&nbsp;<span class="line-rank-num">{{ item.rank }}</span>&nbsp;名</b>
                <span v-if="item.deleted" class="self-tag">已删除</span>
              </span>
              <span v-if="!scope.row.breakdown.length" class="muted-text">—</span>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="是否条线负责人" width="140" align="left">
          <template slot-scope="scope">
            <span v-if="scope.row.lineLeader" class="leader-yes">是（{{ scope.row.leaderLineNames }}）</span>
            <span v-else class="leader-no">否</span>
          </template>
        </el-table-column>
      </el-table>

      <div class="waiting-section">
        <div class="waiting-title">
          待评价成员 <span class="waiting-count">{{ waiting.length }}</span> 人，不参与综合排名
          <span class="waiting-hint">主观评价暂无名次（未保存排名且无主观分），暂不计算综合指数与名次</span>
        </div>
        <div v-if="!waiting.length" class="waiting-empty">暂无待评价成员</div>
        <div v-else class="waiting-grid">
          <div v-for="person in waiting" :key="person.personId" class="waiting-item">
            <div class="waiting-person">
              <span class="avatar avatar--sm">{{ initial(person.personName) }}</span>
              <span class="person-name">{{ person.personName }}</span>
              <span v-if="person.lineLeader" class="mini-tag mini-tag--leader">{{ person.leaderLineNames }}负责人</span>
            </div>
            <div class="waiting-metrics">
              <template v-if="isPointMode">
                <span>条线平均得分 <b>{{ fixed2(person.lineAvgPoints) }}</b><span class="avg-rank-unit">分</span></span>
                <span>条线平均名次 <b>{{ fixed2(person.lineAvgRank) }}</b><span class="avg-rank-unit">名</span></span>
              </template>
              <template v-else>
                <span>条线平均名次 <b>{{ fixed2(person.lineAvgRank) }}</b><span class="avg-rank-unit">名</span></span>
                <span>条线积分 <b :class="scoreClass(person.totalScore)">{{ fmtScore(person.totalScore) }}</b></span>
              </template>
            </div>
          </div>
        </div>
      </div>
    </div>
  </div>
</template>

<script>
import { CODE_SUCCESS } from '@/constants';
import { getComprehensiveRanking } from '@/api/lineApi';
import LinePeriodBar from '@/components/line/LinePeriodBar.vue';

/**
 * 综合排名（P-02）：按主观评价名次与条线平均名次加权得综合指数；支持年度/季度/月度周期；数值全部来自服务端。
 */
export default {
  name: 'LineContribution',
  components: { LinePeriodBar },
  data() {
    return {
      loading: false,
      loadError: '',
      year: null,
      periodType: 'YEAR',
      periodNo: null,
      years: [],
      data: null
    };
  },
  computed: {
    setting() {
      return this.data ? this.data.setting : null;
    },
    /** 当前综合排名口径：true 为加权分数，false 为加权名次 */
    isPointMode() {
      const mode = (this.data && this.data.rankingMode) || (this.setting && this.setting.rankingMode);
      return mode === 'POINT';
    },
    pageDesc() {
      if (this.isPointMode) {
        return '按年度配置将主观得分与条线平均得分加权合成为综合得分（名次折算为 n、n−1…1 分，数值越大越靠前）；支持按年度 / 季度 / 月度查看构成、公式与待评价成员。';
      }
      return '按年度配置将主观评价名次与条线平均名次加权合成为综合指数（数值越小越靠前）；支持按年度 / 季度 / 月度查看构成、公式与待评价成员。';
    },
    rows() {
      return this.data ? this.data.rows || [] : [];
    },
    waiting() {
      return this.data ? this.data.waiting || [] : [];
    },
    formulaText() {
      return this.data ? this.data.formulaText : '';
    },
    ruleSummary() {
      return this.data ? this.data.ruleSummary : '';
    },
    readonly() {
      return this.data ? !!this.data.readonly : false;
    },
    periodLabel() {
      if (this.data && this.data.periodLabel) {
        return this.data.periodLabel;
      }
      return this.year ? this.year + '年度' : '';
    },
    /** 综合名次并列集合：名次 → 是否多人同名次 */
    compositeTieMap() {
      const count = {};
      this.rows.forEach(r => {
        if (r.rank !== null && r.rank !== undefined) {
          count[r.rank] = (count[r.rank] || 0) + 1;
        }
      });
      const map = {};
      Object.keys(count).forEach(k => {
        if (count[k] > 1) {
          map[k] = true;
        }
      });
      return map;
    },
    /** 主观名次并列集合：名次 → 是否多人同名次 */
    subjectiveTieMap() {
      const count = {};
      this.rows.forEach(r => {
        if (this.hasRank(r.subjectiveRank)) {
          count[r.subjectiveRank] = (count[r.subjectiveRank] || 0) + 1;
        }
      });
      const map = {};
      Object.keys(count).forEach(k => {
        if (count[k] > 1) {
          map[k] = true;
        }
      });
      return map;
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
    this.load();
  },
  methods: {
    fixed2(value) {
      return Number(value == null ? 0 : value).toFixed(2);
    },
    fmtScore(value) {
      const num = Number(value == null ? 0 : value);
      return (num > 0 ? '+' : '') + num.toFixed(2);
    },
    scoreClass(value) {
      const num = Number(value == null ? 0 : value);
      return num > 0 ? 'score-pos' : (num < 0 ? 'score-neg' : 'score-zero');
    },
    hasRank(rank) {
      return rank !== null && rank !== undefined && rank !== '';
    },
    /** 名次档位：前三名分别用主色实心 / 主色浅底 / 琥珀浅底，其余中性 */
    rankTier(rank) {
      const n = Number(rank);
      if (n === 1) {
        return 'is-first';
      }
      if (n === 2) {
        return 'is-second';
      }
      if (n === 3) {
        return 'is-third';
      }
      return '';
    },
    isCompositeTie(rank) {
      return !!this.compositeTieMap[rank];
    },
    isSubjectiveTie(rank) {
      return !!this.subjectiveTieMap[rank];
    },
    initial(name) {
      return (name || '?').slice(0, 1);
    },
    onPeriodChange(payload) {
      this.year = payload.year;
      this.periodType = payload.periodType;
      this.periodNo = payload.periodNo;
      this.load();
    },
    load() {
      this.loading = true;
      this.loadError = '';
      const params = { periodType: this.periodType };
      if (this.year) params.year = this.year;
      if (this.periodType !== 'YEAR' && this.periodNo) params.periodNo = this.periodNo;
      getComprehensiveRanking(params)
        .then(res => {
          if (res.code === CODE_SUCCESS) {
            this.data = res.data;
            this.year = res.data.year;
            this.periodType = res.data.periodType || 'YEAR';
            this.periodNo = res.data.periodNo == null ? null : res.data.periodNo;
            this.years = (res.data.setting && res.data.setting.availableYears) || [this.year];
          } else {
            this.loadError = res.msg || '综合排名加载失败';
          }
        })
        .catch(err => {
          this.loadError = (err && err.message) || '综合排名加载失败';
        })
        .then(() => {
          this.loading = false;
        });
    }
  }
};
</script>

<style scoped>
.page-head { margin-bottom: var(--space-4); }
.page-head .page-title { margin-bottom: var(--space-1); }
.page-desc { margin: 0; font-size: var(--text-sm); color: var(--color-neutral-500); }
.toolbar { display: flex; align-items: center; justify-content: space-between; margin-bottom: var(--space-4); }
.filters { display: flex; align-items: center; gap: var(--space-3); }
.filter-label { font-size: var(--text-sm); color: var(--color-neutral-500); }
.error-bar { display: flex; justify-content: space-between; margin-bottom: var(--space-3); padding: var(--space-2) var(--space-4); color: var(--color-danger); background-color: var(--color-danger-bg); border: 1px solid var(--color-danger-border); border-radius: var(--radius-md); font-size: var(--text-sm); }
.formula-card { margin-bottom: var(--space-4); padding: var(--space-4) var(--space-4) var(--space-4) var(--space-5); background-color: var(--color-neutral-50); border: 1px solid var(--color-neutral-200); border-left: 3px solid var(--color-primary-500); border-radius: var(--radius-md); }
.formula-head { display: flex; align-items: center; justify-content: space-between; flex-wrap: wrap; gap: var(--space-2) var(--space-3); margin-bottom: var(--space-2); }
.formula-title { font-size: var(--text-body); font-weight: 600; color: var(--color-neutral-800); }
.formula-chips { display: flex; flex-wrap: wrap; gap: var(--space-2); }
.chip { padding: 2px var(--space-2); background-color: var(--color-neutral-0); border: 1px solid var(--color-neutral-200); border-radius: var(--radius-full); font-size: var(--text-caption); color: var(--color-neutral-500); }
.chip--mode { border-color: var(--color-primary-200); background-color: var(--color-primary-50); color: var(--color-primary-700); font-weight: 600; }
.chip b { margin-left: var(--space-1); font-weight: 600; color: var(--color-neutral-700); font-family: var(--font-num); font-variant-numeric: tabular-nums; }
.formula-text { font-size: var(--text-sm); line-height: var(--lh-sm); color: var(--color-neutral-700); }
.formula-text.muted { color: var(--color-neutral-500); }
.rank-tag { display: inline-flex; align-items: center; gap: 4px; height: 24px; padding: 0 9px; border: 1px solid var(--color-neutral-200); border-radius: var(--radius-full); background-color: var(--color-neutral-0); color: var(--color-neutral-600); font-size: var(--text-caption); line-height: 1; white-space: nowrap; }
.rank-tag-text { display: inline-flex; align-items: baseline; gap: 2px; flex: 0 0 auto; }
.rank-tag b { font-family: var(--font-num); font-variant-numeric: tabular-nums; font-size: var(--text-sm); font-weight: 700; }
.rank-tag--sm { height: 22px; padding: 0 8px; }
.rank-tag--sm b { font-size: var(--text-caption); }
.rank-tag.is-first { border-color: transparent; background-image: linear-gradient(135deg, var(--color-primary-500) 0%, var(--color-primary-600) 100%); color: var(--color-neutral-0); box-shadow: var(--shadow-sm); }
.rank-tag.is-second { border-color: var(--color-primary-200); background-color: var(--color-primary-50); color: var(--color-primary-700); }
.rank-tag.is-third { border-color: var(--color-warning-border); background-color: var(--color-warning-bg); color: var(--color-warning); }
/* 主观名次为参考项：不用实心主色，避免与综合名次抢视觉 */
.rank-tag--sub { background-color: var(--color-neutral-50); border-color: var(--color-neutral-200); color: var(--color-neutral-600); }
.rank-tag--sub.is-first { background-image: none; background-color: var(--color-primary-50); border-color: var(--color-primary-200); color: var(--color-primary-700); box-shadow: none; }
.rank-tag--sub.is-second, .rank-tag--sub.is-third { background-color: var(--color-neutral-50); border-color: var(--color-neutral-200); color: var(--color-neutral-600); }
.rank-tie { display: inline-flex; align-items: center; flex: 0 0 auto; height: 16px; padding: 0 4px; border-radius: var(--radius-xs); background-color: var(--color-neutral-100); color: var(--color-neutral-600); font-style: normal; font-size: var(--text-caption); line-height: 1; }
.rank-tag.is-first .rank-tie { background-color: var(--color-neutral-0); color: var(--color-primary-600); }
.rank-tag.is-second .rank-tie { background-color: var(--color-neutral-0); color: var(--color-primary-700); }
.rank-tag.is-third .rank-tie { background-color: var(--color-neutral-0); color: var(--color-warning); }
.rank-tag--sub .rank-tie { background-color: var(--color-neutral-0); color: var(--color-neutral-600); }
.rank-tag--sub.is-first .rank-tie { color: var(--color-primary-700); }
.avg-rank { display: inline-flex; align-items: baseline; gap: 1px; }
.avg-rank-unit { margin-left: 2px; font-size: var(--text-caption); color: var(--color-neutral-400); }
.score-cell { display: inline-flex; align-items: baseline; gap: 4px; }
.point-val { font-family: var(--font-num); font-variant-numeric: tabular-nums; font-size: var(--text-sm); font-weight: 700; color: var(--color-neutral-800); }
.score-sub { font-style: normal; font-size: var(--text-caption); color: var(--color-neutral-400); white-space: nowrap; }
.rank-tie--inline { background-color: var(--color-neutral-100); color: var(--color-neutral-600); }
.line-points { flex: 0 0 auto; font-family: var(--font-num); font-variant-numeric: tabular-nums; font-size: var(--text-caption); font-weight: 600; color: var(--color-primary-700); }
.is-point-mode .breakdown { gap: var(--space-1); }
.person-cell { display: inline-flex; align-items: center; gap: var(--space-2); }
.avatar { display: inline-flex; align-items: center; justify-content: center; width: 28px; height: 28px; flex-shrink: 0; border-radius: var(--radius-full); background-color: var(--color-primary-50); color: var(--color-primary-700); font-size: var(--text-caption); font-weight: 600; }
.avatar--sm { width: 24px; height: 24px; }
.person-name { font-size: var(--text-sm); font-weight: 500; color: var(--color-neutral-800); }
.mini-tag { display: inline-flex; align-items: center; height: 18px; padding: 0 6px; margin-left: var(--space-1); border-radius: var(--radius-sm); font-size: var(--text-caption); line-height: 18px; }
.mini-tag--leader { color: var(--color-info); background-color: var(--color-info-bg); }
.num, .signed, .contribution, .line-rank-num { font-family: var(--font-num); font-variant-numeric: tabular-nums; }
.signed { font-weight: 600; }
.score-pos { color: var(--color-success); }
.score-neg { color: var(--color-danger); }
.score-zero { color: var(--color-neutral-500); }
.contribution { font-size: var(--text-body); font-weight: 700; color: var(--color-primary-700); }
.breakdown { display: flex; flex-wrap: wrap; gap: var(--space-2); }
.breakdown-item { display: inline-flex; align-items: center; gap: var(--space-1); padding: 2px var(--space-2); background-color: var(--color-neutral-50); border: 1px solid var(--color-neutral-200); border-radius: var(--radius-sm); font-size: var(--text-caption); color: var(--color-neutral-600); }
.breakdown-name { min-width: 0; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.line-rank { display: inline-flex; align-items: center; flex: 0 0 auto; height: 20px; padding: 0 6px; border-radius: var(--radius-full); background-color: var(--color-neutral-0); border: 1px solid var(--color-neutral-200); font-size: var(--text-caption); font-weight: 400; color: var(--color-neutral-500); }
.line-rank-num { font-family: var(--font-num); font-variant-numeric: tabular-nums; font-weight: 700; color: var(--color-primary-700); }
.self-tag { margin-left: var(--space-1); padding: 0 4px; border: 1px solid var(--color-neutral-200); border-radius: var(--radius-xs); color: var(--color-neutral-500); }
.leader-yes { display: inline-block; padding: 2px var(--space-2); border-radius: var(--radius-full); background-color: var(--color-info-bg); color: var(--color-info); font-size: var(--text-caption); }
.leader-no { color: var(--color-neutral-400); font-size: var(--text-caption); }
.waiting-section { margin-top: var(--space-5); padding-top: var(--space-4); border-top: 1px solid var(--color-neutral-200); }
.waiting-title { margin-bottom: var(--space-3); font-size: var(--text-sm); font-weight: 600; color: var(--color-neutral-800); }
.waiting-count { display: inline-flex; align-items: center; justify-content: center; min-width: 20px; height: 20px; padding: 0 6px; margin: 0 2px; border-radius: var(--radius-full); background-color: var(--color-neutral-100); color: var(--color-neutral-700); font-family: var(--font-num); font-size: var(--text-caption); }
.waiting-hint { margin-left: var(--space-2); font-size: var(--text-caption); font-weight: 400; color: var(--color-neutral-500); }
.waiting-grid { display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); gap: var(--space-3); }
.waiting-item { display: flex; flex-direction: column; gap: var(--space-2); padding: var(--space-3); background-color: var(--color-neutral-0); border: 1px solid var(--color-neutral-200); border-radius: var(--radius-md); transition: border-color var(--duration-fast) var(--ease-standard); }
.waiting-item:hover { border-color: var(--color-neutral-300); }
.waiting-person { display: flex; align-items: center; gap: var(--space-2); }
.waiting-person .mini-tag { margin-left: 0; }
.waiting-metrics { display: flex; gap: var(--space-4); padding-left: 32px; font-size: var(--text-caption); color: var(--color-neutral-500); }
.waiting-metrics b { font-family: var(--font-num); font-variant-numeric: tabular-nums; color: var(--color-neutral-700); }
.waiting-empty, .table-empty { padding: var(--space-5); text-align: center; font-size: var(--text-sm); color: var(--color-neutral-500); }
.muted-text { color: var(--color-neutral-400); }
@media (max-width: 1200px) {
  .waiting-grid { grid-template-columns: repeat(2, minmax(0, 1fr)); }
}
</style>
