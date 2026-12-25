<template>
  <div class="page">
    <div class="page-head">
      <h2 class="page-title">条线设置</h2>
      <p class="page-desc">维护评价维度、负责人与年度评分规则；综合排名按主观评价名次与条线平均名次加权计算；人员请假请在「人员管理」中修改，团队负责人由账号角色分配。</p>
    </div>

    <div class="panel">
      <el-tabs v-model="tab">
        <el-tab-pane label="条线维护" name="lines">
          <div class="toolbar">
            <div class="filters">
              <span class="filter-label">共 {{ lines.length }} 条有效维度</span>
            </div>
            <el-button type="primary" size="small" @click="openCreate">新增条线</el-button>
          </div>
          <el-table v-loading="loading" :data="lines" border>
            <template slot="empty"><div class="table-empty">暂无有效条线，请点击「新增条线」</div></template>
            <el-table-column label="条线名称" min-width="160">
              <template slot-scope="scope">
                <span class="line-name">{{ scope.row.lineName }}</span>
                <span v-if="scope.row.deleted" class="mini-tag">已删除</span>
              </template>
            </el-table-column>
            <el-table-column label="负责人" min-width="150">
              <template slot-scope="scope">
                <span v-if="scope.row.leaderState === 'OK'" class="leader-ok">{{ scope.row.leaderName }}</span>
                <span v-else-if="scope.row.leaderState === 'UNAVAILABLE'" class="leader-bad">
                  {{ scope.row.leaderStateText }}
                </span>
                <span v-else class="muted-text">{{ scope.row.leaderStateText }}</span>
              </template>
            </el-table-column>
            <el-table-column label="参评人数" width="100" prop="participantCount" />
            <el-table-column label="说明" min-width="220">
              <template slot-scope="scope">
                <span v-if="scope.row.description" :title="scope.row.description">{{ scope.row.description }}</span>
                <span v-else class="muted-text">—</span>
              </template>
            </el-table-column>
            <el-table-column label="创建时间" width="170">
              <template slot-scope="scope"><span class="num">{{ scope.row.createdAt || '—' }}</span></template>
            </el-table-column>
            <el-table-column label="操作" width="210">
              <template slot-scope="scope">
                <el-button type="text" @click="openEdit(scope.row)">编辑</el-button>
                <el-button type="text" class="perf-link" @click="openPerf(scope.row)">指标/规则</el-button>
                <el-button type="text" class="danger-text" @click="confirmDelete(scope.row)">删除</el-button>
              </template>
            </el-table-column>
          </el-table>
          <p class="tip">预置 7 条维度均可逻辑删除：删除后退出本年度及以后统计，历史记录保留，名称可重新使用。</p>
        </el-tab-pane>

        <el-tab-pane label="评分与排名规则" name="rules">
          <div class="rule-toolbar">
            <span class="filter-label">年度</span>
            <el-select v-model="ruleYear" style="width: 120px" @change="loadSetting">
              <el-option v-for="item in years" :key="item" :label="String(item)" :value="item" />
            </el-select>
            <el-tag v-if="setting && setting.readonly" type="warning" size="small">历史年度只读</el-tag>
            <span class="rule-hint">保存后当前年度排名立即重算；历史年度按各自配置计算。</span>
          </div>

          <el-form :model="ruleForm" label-width="150px" size="small" class="rule-form">
            <el-form-item label="综合排名计算方式">
              <el-radio-group v-model="ruleForm.rankingMode" :disabled="readonly">
                <el-radio label="RANK">加权名次（越小越靠前）</el-radio>
                <el-radio label="POINT">加权分数（越大越靠前）</el-radio>
              </el-radio-group>
              <span class="form-hint">加权分数：第 1 名 n 分、第 2 名 n−1 分……（n 为当期参评人数），再按下方权重加权</span>
            </el-form-item>
            <el-form-item :label="isPointMode ? '主观得分权重' : '主观名次权重'">
              <el-input-number v-model="ruleForm.subjectiveWeight" :min="0" :max="100" :precision="0" :disabled="readonly" />
              <span class="unit">%</span>
            </el-form-item>
            <el-form-item :label="isPointMode ? '条线得分权重' : '条线名次权重'">
              <el-input-number v-model="ruleForm.objectiveWeight" :min="0" :max="100" :precision="0" :disabled="readonly" />
              <span class="unit">%</span>
              <span class="form-hint">两者之和须为 100</span>
            </el-form-item>
            <el-form-item label="计分说明">
              <div class="summary-box">加权名次：综合指数 = 主观名次 × 权重% + 条线平均名次 × 权重%（越小越靠前）；加权分数：主观得分与条线平均得分（名次折算为 n、n−1…1 分）按权重合成综合得分（越大越靠前）。条线积分与主观分仅用于产生名次。</div>
            </el-form-item>
            <el-form-item label="并列名次方式">
              <el-radio-group v-model="ruleForm.tieMode" :disabled="readonly">
                <el-radio label="COMPETITION">占位（1、2、2、4）</el-radio>
                <el-radio label="DENSE">不占位（1、2、2、3）</el-radio>
              </el-radio-group>
            </el-form-item>
            <el-form-item label="同分辅助排序">
              <el-checkbox-group v-model="ruleForm.tieBreakers" :disabled="readonly">
                <el-checkbox label="RECENT_RECORD_TIME">最近一次有效加减分时间（较近优先）</el-checkbox>
                <el-checkbox label="SUBJECTIVE_SCORE">主观评价更优优先（名次更靠前 / 评分更高）</el-checkbox>
              </el-checkbox-group>
              <span class="form-hint">按顺序依次比较；最多 2 项，可不选（同分直接并列）</span>
            </el-form-item>
            <el-form-item label="规则摘要">
              <div class="summary-box">{{ setting ? setting.dimensionRuleSummary : '—' }}</div>
              <div class="summary-box">{{ setting ? setting.comprehensiveRuleSummary : '—' }}</div>
              <div class="summary-box">{{ setting ? setting.formulaText : '—' }}</div>
            </el-form-item>
          </el-form>
          <div class="rule-actions">
            <el-button type="primary" :loading="saving" :disabled="readonly" @click="saveRule">保存规则</el-button>
          </div>
        </el-tab-pane>
      </el-tabs>
    </div>

    <el-dialog :title="dialogMode === 'create' ? '新增条线' : '编辑条线'" :visible.sync="dialogVisible" width="520px" :close-on-click-modal="false">
      <el-form :model="form" label-width="96px" size="small">
        <el-form-item label="条线名称">
          <el-input v-model="form.lineName" maxlength="30" placeholder="1–30 个字符，未删除维度内唯一" />
        </el-form-item>
        <el-form-item label="负责人">
          <el-select v-model="form.leaderPersonId" placeholder="选填；仅参评成员可担任" clearable filterable style="width: 100%">
            <el-option v-for="person in participants" :key="person.personId" :label="person.personName" :value="person.personId" />
          </el-select>
          <p class="form-hint">留空表示待分配；团队负责人、请假与离场人员不可担任。同一人可负责多条维度。</p>
        </el-form-item>
        <el-form-item label="说明">
          <el-input v-model="form.description" type="textarea" :rows="3" maxlength="200" placeholder="选填，≤200 字；用于区分相近维度" />
        </el-form-item>
      </el-form>
      <div slot="footer">
        <el-button size="small" @click="dialogVisible = false">取消</el-button>
        <el-button size="small" type="primary" :loading="saving" @click="submitLine">确定</el-button>
      </div>
    </el-dialog>

    <!-- 绩效指标与积分规则：按条线 + 年度配置，仅作展示与人工加减分参考，全员可在条线排名页看到 -->
    <el-dialog
      :title="'绩效指标与积分规则 · ' + (perfLine.lineName || '')"
      :visible.sync="perfVisible"
      width="780px"
      :close-on-click-modal="false"
    >
      <div class="perf-toolbar">
        <span class="filter-label">年度</span>
        <el-select v-model="perfYear" size="small" style="width: 110px" @change="loadPerf">
          <el-option v-for="item in years" :key="'py' + item" :label="String(item)" :value="item" />
        </el-select>
        <el-tag v-if="perfReadonly" type="warning" size="small">历史年度只读</el-tag>
        <span class="perf-tip">仅作展示与人工加减分参考，不自动计分；保存后所有成员在条线排名页可见。</span>
      </div>
      <div v-if="perfReadonly" class="perf-notice">当前为历史年度配置，仅可查看，如需调整请切换到当前年度。</div>

      <div class="perf-section">
        <div class="perf-section-head">
          <span class="perf-section-title">绩效指标</span>
          <span class="perf-section-sub">最多 10 条 · 已填 {{ perfForm.indicators.length }} 条</span>
        </div>
        <div v-if="!perfForm.indicators.length" class="perf-empty">暂无绩效指标，点击下方「添加指标」录入</div>
        <div v-for="(item, idx) in perfForm.indicators" :key="'ind' + idx" class="perf-row perf-row--indicator">
          <el-input v-model="item.indicatorName" size="small" maxlength="30" placeholder="指标名称（必填，≤30 字）" :disabled="perfReadonly" />
          <el-input v-model="item.targetText" size="small" maxlength="50" placeholder="目标值 / 衡量标准（选填）" :disabled="perfReadonly" />
          <el-input v-model="item.description" size="small" maxlength="200" placeholder="考核口径说明（选填）" :disabled="perfReadonly" />
          <el-button
            v-if="!perfReadonly"
            type="text"
            class="danger-text perf-del"
            icon="el-icon-delete"
            @click="removeIndicator(idx)"
          />
        </div>
        <el-button v-if="!perfReadonly" size="small" icon="el-icon-plus" :disabled="perfForm.indicators.length >= 10" @click="addIndicator">
          添加指标
        </el-button>
      </div>

      <div class="perf-section">
        <div class="perf-section-head">
          <span class="perf-section-title">积分规则</span>
          <span class="perf-section-sub">最多 10 条 · 已填 {{ perfForm.rules.length }} 条</span>
        </div>
        <div v-if="!perfForm.rules.length" class="perf-empty">暂无积分规则，点击下方「添加规则」录入</div>
        <div v-for="(item, idx) in perfForm.rules" :key="'rule' + idx" class="perf-row perf-row--rule">
          <el-input v-model="item.ruleName" size="small" maxlength="30" placeholder="规则名称（必填，≤30 字）" :disabled="perfReadonly" />
          <el-input v-model="item.ruleDesc" size="small" maxlength="200" placeholder="规则说明：分值 / 触发条件（必填，≤200 字）" :disabled="perfReadonly" />
          <el-button
            v-if="!perfReadonly"
            type="text"
            class="danger-text perf-del"
            icon="el-icon-delete"
            @click="removeRule(idx)"
          />
        </div>
        <el-button v-if="!perfReadonly" size="small" icon="el-icon-plus" :disabled="perfForm.rules.length >= 10" @click="addRule">
          添加规则
        </el-button>
        <div v-if="!perfReadonly && prevPerf && (prevPerf.indicators.length || prevPerf.rules.length)" class="perf-copy">
          <span>本年度尚未配置，可沿用 {{ perfYear - 1 }} 年度配置：</span>
          <el-button type="text" @click="applyPrevPerf">沿用上一年度</el-button>
        </div>
      </div>

      <div slot="footer">
        <el-button size="small" @click="perfVisible = false">取消</el-button>
        <el-button v-if="!perfReadonly" size="small" type="primary" :loading="perfSaving" @click="savePerf">保存配置</el-button>
      </div>
    </el-dialog>
  </div>
</template>

<script>
import { CODE_SUCCESS } from '@/constants';
import {
  createLine,
  deleteLine,
  getLineOverview,
  getLinePerf,
  getLineSetting,
  saveLinePerf,
  saveLineSetting,
  updateLine
} from '@/api/lineApi';

/**
 * 条线设置（P-04）：条线维护与年度规则配置（仅系统管理员）。
 */
export default {
  name: 'LineSettings',
  data() {
    return {
      tab: 'lines',
      loading: false,
      saving: false,
      lines: [],
      participants: [],
      dialogVisible: false,
      dialogMode: 'create',
      form: { lineId: '', lineName: '', leaderPersonId: '', description: '' },
      perfVisible: false,
      perfLine: { lineId: '', lineName: '' },
      perfYear: null,
      perfReadonly: false,
      perfLoading: false,
      perfSaving: false,
      prevPerf: null,
      perfForm: { indicators: [], rules: [] },
      ruleYear: null,
      years: [],
      setting: null,
      ruleForm: {
        year: null,
        rankingMode: 'RANK',
        subjectiveWeight: 50,
        objectiveWeight: 50,
        objectiveBaseScore: 0,
        tieMode: 'COMPETITION',
        tieBreakers: ['RECENT_RECORD_TIME']
      }
    };
  },
  computed: {
    readonly() {
      return this.setting ? !!this.setting.readonly : false;
    },
    /** 当前表单选择的综合排名口径是否为加权分数 */
    isPointMode() {
      return this.ruleForm.rankingMode === 'POINT';
    }
  },
  created() {
    this.loadLines();
  },
  methods: {
    loadLines() {
      this.loading = true;
      getLineOverview({})
        .then(res => {
          if (res.code === CODE_SUCCESS) {
            this.lines = res.data.lines || [];
            this.participants = res.data.participants || [];
            this.ruleYear = res.data.year;
            this.years = (res.data.setting && res.data.setting.availableYears) || [res.data.year];
            this.loadSetting();
          }
        })
        .catch(() => {})
        .then(() => {
          this.loading = false;
        });
    },
    openCreate() {
      this.dialogMode = 'create';
      this.form = { lineId: '', lineName: '', leaderPersonId: '', description: '' };
      this.dialogVisible = true;
    },
    openEdit(row) {
      this.dialogMode = 'edit';
      this.form = {
        lineId: row.lineId,
        lineName: row.lineName,
        leaderPersonId: row.leaderPersonId || '',
        description: row.description || ''
      };
      this.dialogVisible = true;
    },
    submitLine() {
      const name = (this.form.lineName || '').trim();
      if (!name || name.length > 30) {
        this.$message.warning('条线名称须为 1–30 个字符');
        return;
      }
      const payload = {
        lineName: name,
        leaderPersonId: this.form.leaderPersonId || null,
        description: this.form.description || ''
      };
      if (this.dialogMode === 'edit') {
        payload.lineId = this.form.lineId;
      }
      this.saving = true;
      const request = this.dialogMode === 'create' ? createLine(payload) : updateLine(payload);
      request
        .then(res => {
          if (res.code === CODE_SUCCESS) {
            this.$message.success(this.dialogMode === 'create' ? '条线已创建' : '条线已更新');
            this.dialogVisible = false;
            this.loadLines();
          } else {
            this.$message.error(res.msg || '保存失败');
          }
        })
        .catch(() => {})
        .then(() => {
          this.saving = false;
        });
    },
    confirmDelete(row) {
      this.$confirm(
        '删除后该条线不再参与本年度及以后年度的排名与贡献度计算，历史记录保留；条线名称可被重新使用。',
        '确认删除条线「' + row.lineName + '」？',
        { type: 'warning', confirmButtonText: '确认删除' }
      )
        .then(() => deleteLine({ lineId: row.lineId }))
        .then(res => {
          if (res && res.code === CODE_SUCCESS) {
            this.$message.success('条线已删除');
            this.loadLines();
          } else if (res) {
            this.$message.error(res.msg || '删除失败');
          }
        })
        .catch(() => {});
    },
    openPerf(row) {
      this.perfLine = { lineId: row.lineId, lineName: row.lineName };
      this.perfYear = this.ruleYear || (this.years.length ? this.years[0] : new Date().getFullYear());
      this.prevPerf = null;
      this.perfForm = { indicators: [], rules: [] };
      this.perfVisible = true;
      this.loadPerf();
    },
    loadPerf() {
      if (!this.perfLine.lineId || !this.perfYear) {
        return;
      }
      this.perfLoading = true;
      this.prevPerf = null;
      getLinePerf({ lineId: this.perfLine.lineId, year: this.perfYear })
        .then(res => {
          if (res.code !== CODE_SUCCESS) {
            this.$message.error(res.msg || '加载绩效指标失败');
            return;
          }
          this.applyPerf(res.data);
          // 当前年度为空时顺带拉取上一年度配置，供「沿用上一年度」一键填充
          if (!this.perfReadonly && !this.perfForm.indicators.length && !this.perfForm.rules.length) {
            return getLinePerf({ lineId: this.perfLine.lineId, year: this.perfYear - 1 })
              .then(prev => {
                if (prev.code === CODE_SUCCESS && prev.data
                  && ((prev.data.indicators && prev.data.indicators.length) || (prev.data.rules && prev.data.rules.length))) {
                  this.prevPerf = prev.data;
                }
              })
              .catch(() => {});
          }
          return null;
        })
        .catch(() => {})
        .then(() => {
          this.perfLoading = false;
        });
    },
    applyPerf(data) {
      const indicators = ((data && data.indicators) || []).map(item => ({
        indicatorName: item.indicatorName || '',
        targetText: item.targetText || '',
        description: item.description || ''
      }));
      const rules = ((data && data.rules) || []).map(item => ({
        ruleName: item.ruleName || '',
        ruleDesc: item.ruleDesc || ''
      }));
      this.perfForm = { indicators: indicators, rules: rules };
      this.perfReadonly = !!(data && data.readonly);
    },
    addIndicator() {
      if (this.perfForm.indicators.length >= 10) {
        this.$message.warning('绩效指标最多配置 10 条');
        return;
      }
      this.perfForm.indicators.push({ indicatorName: '', targetText: '', description: '' });
    },
    removeIndicator(idx) {
      this.perfForm.indicators.splice(idx, 1);
    },
    addRule() {
      if (this.perfForm.rules.length >= 10) {
        this.$message.warning('积分规则最多配置 10 条');
        return;
      }
      this.perfForm.rules.push({ ruleName: '', ruleDesc: '' });
    },
    removeRule(idx) {
      this.perfForm.rules.splice(idx, 1);
    },
    applyPrevPerf() {
      if (!this.prevPerf) {
        return;
      }
      this.applyPerf({
        indicators: this.prevPerf.indicators || [],
        rules: this.prevPerf.rules || [],
        readonly: false
      });
      this.perfReadonly = false;
      this.$message.success('已填入 ' + (this.perfYear - 1) + ' 年度配置，可继续修改后保存');
    },
    savePerf() {
      const indicators = [];
      for (let i = 0; i < this.perfForm.indicators.length; i++) {
        const item = this.perfForm.indicators[i];
        const name = (item.indicatorName || '').trim();
        if (!name) {
          this.$message.warning('第 ' + (i + 1) + ' 条绩效指标名称不能为空');
          return;
        }
        indicators.push({
          indicatorName: name,
          targetText: (item.targetText || '').trim(),
          description: (item.description || '').trim()
        });
      }
      const rules = [];
      for (let i = 0; i < this.perfForm.rules.length; i++) {
        const item = this.perfForm.rules[i];
        const name = (item.ruleName || '').trim();
        const desc = (item.ruleDesc || '').trim();
        if (!name) {
          this.$message.warning('第 ' + (i + 1) + ' 条积分规则名称不能为空');
          return;
        }
        if (!desc) {
          this.$message.warning('第 ' + (i + 1) + ' 条积分规则说明不能为空');
          return;
        }
        rules.push({ ruleName: name, ruleDesc: desc });
      }
      this.perfSaving = true;
      saveLinePerf({
        lineId: this.perfLine.lineId,
        year: this.perfYear,
        indicators: indicators,
        rules: rules
      })
        .then(res => {
          if (res.code === CODE_SUCCESS) {
            this.$message.success('绩效指标与积分规则已保存，条线排名页已同步展示');
            this.applyPerf(res.data);
            this.prevPerf = null;
          } else {
            this.$message.error(res.msg || '保存失败');
          }
        })
        .catch(() => {})
        .then(() => {
          this.perfSaving = false;
        });
    },
    loadSetting() {
      getLineSetting({ year: this.ruleYear })
        .then(res => {
          if (res.code !== CODE_SUCCESS) return;
          this.setting = res.data;
          this.ruleYear = res.data.statYear;
          this.ruleForm = {
            year: res.data.statYear,
            rankingMode: res.data.rankingMode || 'RANK',
            subjectiveWeight: res.data.subjectiveWeight,
            objectiveWeight: res.data.objectiveWeight,
            objectiveBaseScore: Number(res.data.objectiveBaseScore),
            tieMode: res.data.tieMode,
            tieBreakers: (res.data.tieBreakers || []).slice()
          };
        })
        .catch(() => {});
    },
    saveRule() {
      const ws = Number(this.ruleForm.subjectiveWeight);
      const wo = Number(this.ruleForm.objectiveWeight);
      if (ws + wo !== 100) {
        this.$message.warning('主观权重与客观权重之和必须为 100');
        return;
      }
      if (!this.ruleForm.tieBreakers || this.ruleForm.tieBreakers.length > 2) {
        this.$message.warning('同分辅助排序项最多 2 项');
        return;
      }
      this.saving = true;
      saveLineSetting({
        year: this.ruleYear,
        rankingMode: this.ruleForm.rankingMode,
        subjectiveWeight: ws,
        objectiveWeight: wo,
        objectiveBaseScore: Number(this.ruleForm.objectiveBaseScore).toFixed(2),
        tieMode: this.ruleForm.tieMode,
        tieBreakers: this.ruleForm.tieBreakers
      })
        .then(res => {
          if (res.code === CODE_SUCCESS) {
            this.$message.success('规则已保存，当前年度排名已按新规则生效');
            this.setting = res.data;
          } else {
            this.$message.error(res.msg || '保存失败');
          }
        })
        .catch(() => {})
        .then(() => {
          this.saving = false;
        });
    }
  }
};
</script>

<style scoped>
.page-head { margin-bottom: var(--space-4); }
.page-head .page-title { margin-bottom: var(--space-1); }
.page-desc { margin: 0; font-size: var(--text-sm); line-height: var(--lh-sm); color: var(--color-neutral-500); }
.toolbar { display: flex; align-items: center; justify-content: space-between; margin-bottom: var(--space-4); }
.filters { display: flex; align-items: center; gap: var(--space-3); }
.filter-label { font-size: var(--text-sm); color: var(--color-neutral-500); }
.line-name { font-size: var(--text-sm); font-weight: 600; color: var(--color-neutral-900); }
.mini-tag { display: inline-flex; align-items: center; height: 18px; padding: 0 6px; margin-left: var(--space-1); border-radius: var(--radius-sm); font-size: var(--text-caption); line-height: 18px; color: var(--color-neutral-500); background-color: var(--color-neutral-100); }
.leader-ok { color: var(--color-success); font-size: var(--text-sm); }
.leader-bad { color: var(--color-danger); font-size: var(--text-sm); }
.muted-text { color: var(--color-neutral-400); }
.num { font-variant-numeric: tabular-nums; font-size: var(--text-sm); }
.danger-text { color: var(--color-danger); }
.tip { margin: var(--space-3) 0 0; font-size: var(--text-caption); color: var(--color-neutral-500); }
.rule-toolbar { display: flex; align-items: center; flex-wrap: wrap; gap: var(--space-3); margin-bottom: var(--space-5); }
.rule-hint { font-size: var(--text-caption); color: var(--color-neutral-500); }
.rule-form { max-width: 720px; }
.unit { margin-left: var(--space-2); color: var(--color-neutral-600); }
.form-hint { display: block; margin-top: var(--space-1); font-size: var(--text-caption); line-height: var(--lh-caption); color: var(--color-neutral-500); }
.summary-box { padding: var(--space-2) var(--space-3); font-size: var(--text-caption); line-height: var(--lh-caption); color: var(--color-neutral-600); background-color: var(--color-neutral-50); border: 1px solid var(--color-neutral-200); border-radius: var(--radius-sm); }
.summary-box + .summary-box { margin-top: var(--space-1); }
.rule-actions { display: flex; justify-content: flex-end; max-width: 720px; }
.table-empty { padding: var(--space-6); text-align: center; font-size: var(--text-sm); color: var(--color-neutral-500); }
.perf-link { color: var(--color-primary-600); }
.perf-toolbar { display: flex; align-items: center; flex-wrap: wrap; gap: var(--space-3); margin-bottom: var(--space-3); }
.perf-tip { font-size: var(--text-caption); color: var(--color-neutral-500); }
.perf-notice { margin-bottom: var(--space-4); padding: var(--space-2) var(--space-3); font-size: var(--text-caption); color: var(--color-warning, #b26a00); background-color: var(--color-warning-bg, #fff7e6); border: 1px solid var(--color-warning-border, #ffe0a3); border-radius: var(--radius-sm); }
.perf-section { margin-bottom: var(--space-5); }
.perf-section-head { display: flex; align-items: baseline; gap: var(--space-2); margin-bottom: var(--space-2); }
.perf-section-title { font-size: var(--text-sm); font-weight: 600; color: var(--color-neutral-900); }
.perf-section-sub { font-size: var(--text-caption); color: var(--color-neutral-500); }
.perf-empty { margin-bottom: var(--space-2); padding: var(--space-3); font-size: var(--text-caption); color: var(--color-neutral-400); background-color: var(--color-neutral-50); border: 1px dashed var(--color-neutral-300); border-radius: var(--radius-sm); text-align: center; }
.perf-row { display: grid; align-items: center; gap: var(--space-2); margin-bottom: var(--space-2); }
.perf-row--indicator { grid-template-columns: 1.1fr 0.9fr 1.6fr 28px; }
.perf-row--rule { grid-template-columns: 0.9fr 2fr 28px; }
.perf-del { padding: 0; font-size: 16px; }
.perf-copy { margin-top: var(--space-2); font-size: var(--text-caption); color: var(--color-neutral-500); }
</style>
