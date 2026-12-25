<template>
  <div class="page">
    <div class="page-head">
      <h2 class="page-title">记录中心</h2>
      <p class="page-desc">加减分记录按角色数据范围展示；历史年度只读，记录撤销后保留且不可恢复。</p>
    </div>

    <div class="toolbar">
      <div class="filters">
        <span class="filter-label">统计年度</span>
        <el-select v-model="year" style="width: 120px" @change="handleSearch">
          <el-option v-for="item in years" :key="item" :label="String(item)" :value="item" />
        </el-select>
        <el-tag v-if="readonly" type="warning" size="small">历史年度只读</el-tag>
      </div>
      <div v-if="canScore && !readonly" class="toolbar-actions">
        <el-button icon="el-icon-plus" class="btn-score-add" @click="openScore(1)">加分</el-button>
        <el-button icon="el-icon-minus" class="btn-score-deduct" @click="openScore(2)">减分</el-button>
      </div>
    </div>

    <div class="panel">
      <div class="filter-row">
        <el-select v-model="scoreQuery.lineId" placeholder="全部条线" clearable style="width: 150px">
          <el-option v-for="line in lineOptions" :key="line.lineId" :label="line.lineName" :value="line.lineId" />
        </el-select>
        <el-input v-model="scoreQuery.memberName" placeholder="成员姓名" clearable style="width: 150px" />
        <el-select v-model="scoreQuery.status" placeholder="全部状态" clearable style="width: 120px">
          <el-option label="有效" :value="1" /><el-option label="已撤销" :value="2" />
        </el-select>
        <el-checkbox v-model="scoreQuery.selfAddOnly">仅本人加分</el-checkbox>
        <el-checkbox v-if="canFull" v-model="scoreQuery.includeDeletedLine">含已删除条线</el-checkbox>
        <el-date-picker
          v-model="scoreRange"
          type="daterange"
          value-format="yyyy-MM-dd HH:mm:ss"
          :default-time="['00:00:00', '23:59:59']"
          start-placeholder="开始日期"
          end-placeholder="结束日期"
          style="width: 260px"
        />
        <el-button type="primary" @click="reload">查询</el-button>
        <el-button type="text" @click="resetScore">重置</el-button>
      </div>

      <div v-if="loadError" class="error-bar">
        <span>{{ loadError }}</span><el-button type="text" @click="reload">重试</el-button>
      </div>

      <el-table v-loading="loading" :data="scoreRows" border>
        <template slot="empty"><div class="table-empty">当前筛选条件下没有加减分记录</div></template>
        <el-table-column label="发生时间" width="160">
          <template slot-scope="scope"><span class="num">{{ scope.row.occurredAt }}</span></template>
        </el-table-column>
        <el-table-column label="年度" width="72" prop="statYear" />
        <el-table-column label="条线" min-width="130">
          <template slot-scope="scope">
            <span>{{ scope.row.lineName }}</span>
            <span v-if="scope.row.lineDeleted" class="mini-tag mini-tag--off">已删除</span>
          </template>
        </el-table-column>
        <el-table-column label="成员" min-width="100" prop="memberName" />
        <el-table-column label="类型" width="90">
          <template slot-scope="scope">
            <span class="dir-tag" :class="scope.row.direction === 1 ? 'dir-add' : 'dir-deduct'">
              {{ scope.row.directionDesc }}
            </span>
          </template>
        </el-table-column>
        <el-table-column label="分值" width="100" align="right">
          <template slot-scope="scope">
            <span class="signed" :class="scope.row.signedScore >= 0 ? 'score-pos' : 'score-neg'">
              {{ fmtScore(scope.row.signedScore) }}
            </span>
          </template>
        </el-table-column>
        <el-table-column label="原因" min-width="180" show-overflow-tooltip prop="reason" />
        <el-table-column label="证明" min-width="180">
          <template slot-scope="scope">
            <span v-if="scope.row.selfAdd" class="mini-tag mini-tag--self">本人加分</span>
            <span v-if="scope.row.proofText" class="proof-text" :title="scope.row.proofText">{{ scope.row.proofText }}</span>
            <el-button
              v-for="file in scope.row.proofFiles"
              :key="file.fileId"
              type="text"
              size="mini"
              @click="preview(file.fileId)"
            >图片</el-button>
            <span v-if="!scope.row.proofText && !scope.row.proofFiles.length" class="muted-text">—</span>
          </template>
        </el-table-column>
        <el-table-column label="操作人" min-width="100" prop="operatorName" />
        <el-table-column label="状态" min-width="180">
          <template slot-scope="scope">
            <span class="status-tag" :class="scope.row.status === 1 ? 'is-valid' : 'is-revoked'">
              {{ scope.row.statusDesc }}
            </span>
            <div v-if="scope.row.status === 2" class="revoke-info">
              撤销人：{{ scope.row.revokedByName || '—' }} · {{ scope.row.revokedAt || '—' }}<br />
              原因：{{ scope.row.revokedReason || '—' }}
            </div>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="80">
          <template slot-scope="scope">
            <el-button v-if="scope.row.revocable" type="text" class="danger-text" @click="openRevoke(scope.row)">撤销</el-button>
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

    <!-- 撤销确认 -->
    <el-dialog title="撤销加减分记录" :visible.sync="revokeVisible" width="480px" :close-on-click-modal="false">
      <p class="revoke-tip">撤销后该记录不再计入本年度积分与排名，原记录保留且不可恢复。</p>
      <el-form label-width="84px" size="small">
        <el-form-item label="撤销原因">
          <el-input v-model="revokeReason" type="textarea" :rows="3" maxlength="200" placeholder="必填，2–200 字" />
        </el-form-item>
      </el-form>
      <div slot="footer">
        <el-button size="small" @click="revokeVisible = false">取消</el-button>
        <el-button size="small" type="primary" :loading="revoking" @click="submitRevoke">确认撤销</el-button>
      </div>
    </el-dialog>

    <el-dialog title="证明图片" :visible.sync="previewVisible" width="640px" append-to-body>
      <div v-if="previewUrl" class="preview-box"><img :src="previewUrl" alt="证明图片" /></div>
    </el-dialog>

    <score-dialog
      ref="scoreDialog"
      :visible.sync="scoreVisible"
      :lines="scoreLines"
      :participants="participants"
      :preset-direction="presetDirection"
      @success="reload"
    />
  </div>
</template>

<script>
import { CODE_SUCCESS, PERM, ROLE_MANAGER, ROLE_TEAM_LEADER } from '@/constants';
import {
  fetchProofFile,
  getLineOverview,
  listScoreRecords,
  revokeScoreRecord
} from '@/api/lineApi';
import ScoreDialog from '@/components/line/ScoreDialog.vue';

/**
 * 记录中心（P-03）：加减分记录筛选、分页、撤销与证明查看；数据范围由服务端裁剪。
 */
export default {
  name: 'LineRecords',
  components: { ScoreDialog },
  data() {
    return {
      loading: false,
      loadError: '',
      year: null,
      years: [],
      scoreQuery: { lineId: '', memberName: '', status: null, selfAddOnly: false, includeDeletedLine: false },
      scoreRange: null,
      pageNo: 1,
      pageSize: 20,
      total: 0,
      scoreRows: [],
      lineOptions: [],
      participants: [],
      readonly: false,
      revokeVisible: false,
      revokeReason: '',
      revoking: false,
      revokeTarget: null,
      previewVisible: false,
      previewUrl: '',
      scoreVisible: false,
      presetDirection: 1
    };
  },
  computed: {
    userInfo() {
      return this.$store.getters.userInfo || {};
    },
    canFull() {
      const roles = this.userInfo.roles || [];
      return roles.some(role => role.roleCode === ROLE_MANAGER || role.roleCode === ROLE_TEAM_LEADER);
    },
    canScore() {
      return this.$store.getters.hasPermission(PERM.LINE_SCORE) && this.scoreLines.length > 0;
    },
    scoreLines() {
      if (this.canFull) {
        return this.lineOptions.filter(line => !line.deleted);
      }
      return this.lineOptions.filter(line => !line.deleted && line.leaderState === 'OK' &&
        !!this.userInfo.personId && line.leaderPersonId === this.userInfo.personId);
    }
  },
  created() {
    const query = this.$route.query || {};
    if (query.year) this.year = Number(query.year);
    this.loadMeta(query);
  },
  methods: {
    fmtScore(value) {
      const num = Number(value == null ? 0 : value);
      return (num > 0 ? '+' : '') + num.toFixed(2);
    },
    loadMeta(query) {
      getLineOverview(this.year ? { year: this.year } : {})
        .then(res => {
          if (res.code !== CODE_SUCCESS) return;
          this.lineOptions = res.data.lines || [];
          this.participants = res.data.participants || [];
          this.year = res.data.year;
          this.readonly = !!res.data.readonly;
          this.years = (res.data.setting && res.data.setting.availableYears) || [this.year];
          if (query.lineId) this.scoreQuery.lineId = query.lineId;
          if (query.member) {
            const person = this.participants.find(p => p.personId === query.member);
            if (person) this.scoreQuery.memberName = person.personName;
          }
          this.reload();
        })
        .catch(() => this.reload());
    },
    reload() {
      this.pageNo = 1;
      this.loadScore();
    },
    buildRange(range) {
      return {
        startTime: range && range.length ? range[0] : null,
        endTime: range && range.length ? range[1] : null
      };
    },
    loadScore() {
      this.loading = true;
      this.loadError = '';
      const params = Object.assign({}, this.scoreQuery, this.buildRange(this.scoreRange), {
        year: this.year, pageNo: this.pageNo, pageSize: this.pageSize
      });
      listScoreRecords(params)
        .then(res => {
          if (res.code === CODE_SUCCESS) {
            this.scoreRows = res.data.list || [];
            this.total = res.data.total || 0;
          } else {
            this.loadError = res.msg || '加减分记录加载失败';
          }
        })
        .catch(err => {
          this.loadError = (err && err.message) || '加减分记录加载失败';
        })
        .then(() => {
          this.loading = false;
        });
    },
    handleSearch() {
      this.loadMeta({});
    },
    resetScore() {
      this.scoreQuery = { lineId: '', memberName: '', status: null, selfAddOnly: false, includeDeletedLine: false };
      this.scoreRange = null;
      this.reload();
    },
    handlePage(pageNo) {
      this.pageNo = pageNo;
      this.loadScore();
    },
    handleSize(pageSize) {
      this.pageSize = pageSize;
      this.pageNo = 1;
      this.loadScore();
    },
    openRevoke(row) {
      this.revokeTarget = row;
      this.revokeReason = '';
      this.revokeVisible = true;
    },
    submitRevoke() {
      const reason = (this.revokeReason || '').trim();
      if (reason.length < 2 || reason.length > 200) {
        this.$message.warning('请输入 2–200 个字符的撤销原因');
        return;
      }
      this.revoking = true;
      revokeScoreRecord({ recordId: this.revokeTarget.id, reason })
        .then(res => {
          if (res.code === CODE_SUCCESS) {
            this.$message.success('记录已撤销');
            this.revokeVisible = false;
            this.loadScore();
          } else {
            this.$message.error(res.msg || '撤销失败');
          }
        })
        .catch(() => {})
        .then(() => {
          this.revoking = false;
        });
    },
    preview(fileId) {
      fetchProofFile(fileId)
        .then(response => {
          const blob = response.data;
          if (!blob || blob.type.indexOf('image/') !== 0) {
            this.$message.error('证明图片读取失败');
            return;
          }
          this.previewUrl = URL.createObjectURL(blob);
          this.previewVisible = true;
        })
        .catch(() => this.$message.error('证明图片读取失败'));
    },
    openScore(direction) {
      this.presetDirection = direction || 1;
      this.scoreVisible = true;
      this.$nextTick(() => {
        if (this.$refs.scoreDialog) this.$refs.scoreDialog.prepare();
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
.filters, .toolbar-actions { display: flex; align-items: center; gap: var(--space-2); }
.toolbar-actions .el-button + .el-button { margin-left: 0; }
.toolbar-actions .el-button { min-width: 82px; font-weight: 600; }
.btn-score-add { background-color: var(--color-success); border-color: var(--color-success); color: var(--color-neutral-0); }
.btn-score-add:hover,
.btn-score-add:focus { background-color: var(--color-success); border-color: var(--color-success); color: var(--color-neutral-0); opacity: 0.9; }
.btn-score-add:active { background-color: var(--color-success); border-color: var(--color-success); color: var(--color-neutral-0); opacity: 0.82; }
.btn-score-deduct { background-color: var(--color-danger); border-color: var(--color-danger); color: var(--color-neutral-0); }
.btn-score-deduct:hover,
.btn-score-deduct:focus { background-color: var(--color-danger-hover); border-color: var(--color-danger-hover); color: var(--color-neutral-0); }
.btn-score-deduct:active { background-color: var(--color-danger-active); border-color: var(--color-danger-active); color: var(--color-neutral-0); }
.filter-label { font-size: var(--text-sm); color: var(--color-neutral-500); }
.filter-row { display: flex; align-items: center; flex-wrap: wrap; gap: var(--space-3); margin-bottom: var(--space-4); }
.error-bar { display: flex; justify-content: space-between; margin-bottom: var(--space-3); padding: var(--space-2) var(--space-4); color: var(--color-danger); background-color: var(--color-danger-bg); border: 1px solid var(--color-danger-border); border-radius: var(--radius-md); font-size: var(--text-sm); }
.num { font-variant-numeric: tabular-nums; font-size: var(--text-sm); }
.mini-tag { display: inline-flex; align-items: center; height: 18px; padding: 0 6px; margin-left: var(--space-1); border-radius: var(--radius-sm); font-size: var(--text-caption); line-height: 18px; }
.mini-tag--off { color: var(--color-neutral-500); background-color: var(--color-neutral-100); }
.mini-tag--self { color: var(--color-warning); background-color: var(--color-warning-bg); }
.dir-tag { display: inline-flex; align-items: center; height: 22px; padding: 0 8px; border-radius: var(--radius-full); font-size: var(--text-caption); line-height: 22px; }
.dir-add { color: var(--color-success); background-color: var(--color-success-bg); }
.dir-deduct { color: var(--color-danger); background-color: var(--color-danger-bg); }
.signed { font-variant-numeric: tabular-nums; font-weight: 600; }
.score-pos { color: var(--color-success); }
.score-neg { color: var(--color-danger); }
.proof-text { display: inline-block; max-width: 130px; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; vertical-align: middle; font-size: var(--text-caption); color: var(--color-neutral-600); }
.status-tag { display: inline-flex; align-items: center; height: 22px; padding: 0 8px; border-radius: var(--radius-full); font-size: var(--text-caption); line-height: 22px; }
.is-valid { color: var(--color-success); background-color: var(--color-success-bg); }
.is-revoked { color: var(--color-neutral-500); background-color: var(--color-neutral-100); }
.revoke-info { margin-top: var(--space-1); font-size: var(--text-caption); line-height: 16px; color: var(--color-neutral-500); }
.danger-text { color: var(--color-danger); }
.revoke-tip { margin: 0 0 var(--space-4); padding: var(--space-3); font-size: var(--text-sm); line-height: var(--lh-sm); color: var(--color-warning); background-color: var(--color-warning-bg); border: 1px solid var(--color-warning-border); border-radius: var(--radius-md); }
.table-empty { padding: var(--space-6); text-align: center; font-size: var(--text-sm); color: var(--color-neutral-500); }
.pager { display: flex; justify-content: flex-end; margin-top: var(--space-4); }
.preview-box { display: flex; justify-content: center; max-height: 520px; overflow: auto; background-color: var(--color-neutral-50); }
.preview-box img { max-width: 100%; }
.muted-text { color: var(--color-neutral-400); }
</style>
