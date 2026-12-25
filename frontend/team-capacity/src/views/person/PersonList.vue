<template>
  <div class="page">
    <h2 class="page-title">人员管理</h2>

    <!-- 统计条：三个数字全部取自接口，前端不重算口径；整行与下方面板同宽（ui.md §7.4） -->
    <div class="stat-row">
      <div v-for="item in statCards" :key="item.key" class="stat-item">
        <span class="stat-icon">
          <app-icon :name="item.icon" :size="20" />
        </span>
        <div class="stat-body">
          <div class="stat-value">{{ stats[item.key] }}</div>
          <div class="stat-label">{{ item.label }}</div>
        </div>
      </div>
    </div>

    <div class="panel">
      <div class="toolbar">
        <div class="filters">
          <el-select v-model="query.personType" placeholder="全部类型" clearable style="width: 120px" @change="handleSearch">
            <el-option v-for="item in personTypeOptions" :key="item.value" :label="item.label" :value="item.value" />
          </el-select>
          <el-select v-model="query.status" placeholder="全部状态" clearable style="width: 120px" @change="handleSearch">
            <el-option v-for="item in personStatusOptions" :key="item.value" :label="item.label" :value="item.value" />
          </el-select>
          <el-input
            v-model="query.keyword"
            placeholder="按姓名搜索"
            clearable
            style="width: 200px"
            @keyup.enter.native="handleSearch"
            @clear="handleSearch"
          />
          <el-button type="primary" @click="handleSearch">查询</el-button>
        </div>
        <div>
          <!-- 写操作按角色隐藏；服务端仍会二次校验 -->
          <el-button v-if="canManage" type="primary" @click="handleCreate">新增人员</el-button>
        </div>
      </div>

      <!--
        批量操作条（ui.md §7.3）：选中 ≥1 行后浮出，primary-50 底 + "已选 N 项" + 操作，不用弹窗。
        仅具备 person:manage 权限点可见（接口本身也校验权限点）。
      -->
      <div v-if="canManage && selected.length" class="batch-bar">
        <span class="batch-count">已选 {{ selected.length }} 项</span>
        <el-button size="small" @click="batchEditVisible = true">批量编辑</el-button>
        <el-button size="small" type="danger" plain :loading="batchDeleting" :disabled="batchSaving" @click="handleBatchDelete">
          批量删除
        </el-button>
        <el-button size="small" type="text" @click="clearSelection">取消选择</el-button>
      </div>

      <el-table
        ref="table"
        v-loading="loading && rows.length > 0"
        :data="rows"
        border
        :row-class-name="rowClassName"
        @selection-change="handleSelectionChange"
      >
        <!-- 三态交给 TableEmpty：加载骨架 / 错误重试 / 具名空态（ui.md §7.3 禁用「暂无数据」四字） -->
        <template slot="empty">
          <table-empty
            :loading="loading"
            :error="loadError"
            error-title="人员列表加载失败"
            empty-text="暂无人员"
            empty-hint="当前筛选条件下没有人员，可清空条件或新增一名成员。"
            action-text="新增人员"
            :show-action="canManage"
            @retry="fetchList"
            @action="handleCreate"
          />
        </template>
        <el-table-column v-if="canManage" type="selection" width="48" />
        <el-table-column prop="personName" label="姓名" width="120" />
        <el-table-column prop="personTypeDesc" label="类型" width="90" />
        <el-table-column label="状态" width="90">
          <template slot-scope="scope">
            <el-tag :type="scope.row.status === 1 ? 'success' : (scope.row.status === 3 ? 'warning' : 'info')" size="small">
              {{ scope.row.statusDesc }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="计产能" width="90">
          <template slot-scope="scope">
            {{ scope.row.capacityFlag === 1 ? '是' : '否' }}
          </template>
        </el-table-column>
        <el-table-column prop="remark" label="备注" min-width="200">
          <template slot-scope="scope">
            <span>{{ scope.row.remark || '—' }}</span>
          </template>
        </el-table-column>
        <el-table-column prop="updatedAt" label="更新时间" width="170" />
        <el-table-column v-if="canManage" label="操作" width="150">
          <template slot-scope="scope">
            <el-button type="text" @click="handleEdit(scope.row)">编辑</el-button>
            <el-button type="text" class="danger-text" @click="handleDelete(scope.row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>

      <div class="pager">
        <el-pagination
          background
          :current-page="query.pageNo"
          :page-size="query.pageSize"
          :page-sizes="[10, 20, 50, 100]"
          :total="total"
          layout="total, sizes, prev, pager, next"
          @current-change="handlePageChange"
          @size-change="handleSizeChange"
        />
      </div>
    </div>

    <person-form-dialog
      :visible="dialogVisible"
      :person="editingPerson"
      @close="dialogVisible = false"
      @saved="handleSaved"
    />
    <batch-edit-dialog
      :visible="batchEditVisible"
      title="批量编辑人员"
      :count="selected.length"
      :fields="batchFields"
      :saving="batchSaving"
      @close="batchEditVisible = false"
      @submit="handleBatchEditSubmit"
    />
  </div>
</template>

<script>
import { batchDeletePersons, batchUpdatePersons, getPersonStats, listPerson, deletePerson } from '@/api/personApi';
import {
  CODE_REFERENCED,
  CODE_SUCCESS,
  PERSON_BATCH_FIELDS,
  PERSON_STATUS_DEPARTED,
  PERSON_STATUS_OPTIONS,
  PERSON_TYPE_OPTIONS,
  PERM
} from '@/constants';
import { notifyBatchResult } from '@/utils/batchResult';
import BatchEditDialog from '@/components/BatchEditDialog.vue';
import TableEmpty from '@/components/TableEmpty.vue';
import PersonFormDialog from './PersonFormDialog.vue';

export default {
  name: 'PersonList',
  components: {
    BatchEditDialog,
    TableEmpty,
    PersonFormDialog
  },
  data() {
    return {
      personTypeOptions: PERSON_TYPE_OPTIONS,
      personStatusOptions: PERSON_STATUS_OPTIONS,
      // 批量编辑字段配置：与后端 PersonBatchUpdateDTO 一一对应
      batchFields: PERSON_BATCH_FIELDS,
      // 统计卡片定义：key 即 stats 字段名，图标名取自 icons.json（ui.md §14.2）
      statCards: [
        { key: 'activeOwnCount', label: '在岗自有', icon: 'person' },
        { key: 'activeOutsourceCount', label: '在岗外援', icon: 'people' },
        { key: 'capacityCount', label: '计产能人数', icon: 'capacity' }
      ],
      stats: {
        activeOwnCount: 0,
        activeOutsourceCount: 0,
        capacityCount: 0
      },
      query: {
        personType: null,
        status: null,
        keyword: '',
        pageNo: 1,
        pageSize: 20,
        sortBy: 'createdAt',
        sortOrder: 'desc'
      },
      rows: [],
      total: 0,
      loading: false,
      // 非空即表格进入错误态，值为可直接展示的原因文案
      loadError: '',
      dialogVisible: false,
      editingPerson: null,
      // 批量操作状态：selected 为当前勾选行，*ing 为接口进行中（按钮 loading/禁用）
      selected: [],
      batchEditVisible: false,
      batchSaving: false,
      batchDeleting: false
    };
  },
  computed: {
    canManage() {
      return this.$store.getters.hasPermission(PERM.PERSON_MANAGE);
    }
  },
  created() {
    this.fetchList();
    this.fetchStats();
  },
  methods: {
    fetchList() {
      this.loading = true;
      this.loadError = '';
      const params = {
        pageNo: this.query.pageNo,
        pageSize: this.query.pageSize,
        sortBy: this.query.sortBy,
        sortOrder: this.query.sortOrder
      };
      if (this.query.personType) {
        params.personType = this.query.personType;
      }
      if (this.query.status) {
        params.status = this.query.status;
      }
      if (this.query.keyword && this.query.keyword.trim()) {
        params.keyword = this.query.keyword.trim();
      }
      listPerson(params)
        .then(res => {
          if (res.code === CODE_SUCCESS) {
            this.rows = res.data.list;
            this.total = res.data.total;
            // 列表刷新后行对象已整体替换，旧勾选不再有效：清空选中，避免对旧 ID 批量操作
            this.clearSelection();
          } else {
            // 错误留在表格里而非一闪而过的 toast：用户能看清原因并就地重试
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

    fetchStats() {
      getPersonStats()
        .then(res => {
          if (res.code === CODE_SUCCESS) {
            this.stats = res.data;
          } else {
            this.$message.error(res.msg || '统计加载失败');
          }
        })
        .catch(() => {});
    },

    handleSearch() {
      this.query.pageNo = 1;
      this.fetchList();
    },

    /**
     * 勾选行的行样式：浅主色底 + 左侧主色竖条（ui.md §7.3「行选中」）。
     * element-ui 2.4 的勾选不会给 tr 加类名，只能靠 row-class-name 自己标。
     */
    rowClassName({ row }) {
      const selected = this.selected.some(item => item.personId === row.personId);
      return selected ? 'row-selected' : '';
    },

    handleSelectionChange(selection) {
      this.selected = selection || [];
    },

    clearSelection() {
      this.selected = [];
      if (this.$refs.table) {
        this.$refs.table.clearSelection();
      }
    },

    /**
     * 批量删除人员：二次确认 → 接口；超过 100 条按 ui.md §7.7 要求输入「删除」确认。
     * 被任务引用的人员会出现在失败明细里（1006），其余继续删除，结果用弹窗逐条列出。
     */
    handleBatchDelete() {
      const count = this.selected.length;
      if (!count) {
        return;
      }
      const personIds = this.selected.map(item => item.personId);
      const confirm = count > 100
        ? this.$prompt(
          '即将删除 ' + count + ' 名人员，删除后不可恢复。请输入「删除」以确认。',
          '批量删除确认',
          {
            type: 'warning',
            inputPattern: /^删除$/,
            inputErrorMessage: '请输入「删除」两个字',
            confirmButtonText: '确认删除'
          }
        )
        : this.$confirm(
          '确认删除选中的 ' + count + ' 名人员？删除后不可恢复；有任务关联的人员不会被删除。',
          '批量删除确认',
          { type: 'warning', confirmButtonText: '确认删除' }
        );
      confirm
        .then(() => {
          this.batchDeleting = true;
          return batchDeletePersons({ personIds })
            .then(res => {
              if (res.code === CODE_SUCCESS) {
                const data = res.data || {};
                notifyBatchResult(this, data, '删除');
                const removed = data.successCount || 0;
                if (removed > 0) {
                  // 整页都被删掉时回退一页，避免停在空页（与单条删除同一处理）
                  if (removed >= this.rows.length && this.query.pageNo > 1) {
                    this.query.pageNo -= 1;
                  }
                  this.clearSelection();
                  this.fetchList();
                  this.fetchStats();
                } else {
                  this.clearSelection();
                }
                return;
              }
              this.$message.error(res.msg || '批量删除失败');
            })
            .catch(() => {})
            .then(() => {
              this.batchDeleting = false;
            });
        })
        .catch(() => {});
    },

    /**
     * 批量编辑提交：payload 只包含勾选字段，其余字段后端保持原值。
     */
    handleBatchEditSubmit(payload) {
      if (!this.selected.length) {
        this.batchEditVisible = false;
        return;
      }
      const params = Object.assign({ personIds: this.selected.map(item => item.personId) }, payload);
      this.batchSaving = true;
      batchUpdatePersons(params)
        .then(res => {
          if (res.code === CODE_SUCCESS) {
            const data = res.data || {};
            notifyBatchResult(this, data, '编辑');
            this.batchEditVisible = false;
            if ((data.successCount || 0) > 0) {
              this.clearSelection();
              this.fetchList();
              this.fetchStats();
            }
          } else {
            this.$message.error(res.msg || '批量编辑失败');
          }
        })
        .catch(() => {})
        .then(() => {
          this.batchSaving = false;
        });
    },

    handlePageChange(pageNo) {
      this.query.pageNo = pageNo;
      this.fetchList();
    },

    handleSizeChange(pageSize) {
      this.query.pageSize = pageSize;
      this.query.pageNo = 1;
      this.fetchList();
    },

    handleCreate() {
      this.editingPerson = null;
      this.dialogVisible = true;
    },

    handleEdit(row) {
      this.editingPerson = row;
      this.dialogVisible = true;
    },

    handleSaved() {
      this.dialogVisible = false;
      this.fetchList();
      this.fetchStats();
    },

    handleDelete(row) {
      this.$confirm('确认删除人员「' + row.personName + '」？删除后不可恢复。', '删除确认', {
        type: 'warning',
        confirmButtonText: '确认删除',
        cancelButtonText: '取消'
      })
        .then(() => {
          return deletePerson({ personId: row.personId });
        })
        .then(res => {
          if (!res) {
            return;
          }
          if (res.code === CODE_SUCCESS) {
            this.$message.success('删除成功');
            // 删掉当前页最后一条时回退一页，避免停在空页
            if (this.rows.length === 1 && this.query.pageNo > 1) {
              this.query.pageNo -= 1;
            }
            this.fetchList();
            this.fetchStats();
            return;
          }
          if (res.code === CODE_REFERENCED) {
            this.offerDepart(row);
            return;
          }
          this.$message.error(res.msg || '删除失败');
        })
        .catch(() => {});
    },

    /**
     * 1006 分支：引导把人员置为离场（保留历史任务关联）
     * @param {Object} row 人员行
     */
    offerDepart(row) {
      this.$confirm('该人员已有任务关联，不能删除。是否改为「离场」？离场后不计入产能，历史任务仍可追溯。', '操作受限', {
        type: 'warning',
        confirmButtonText: '置为离场',
        cancelButtonText: '暂不处理'
      })
        .then(() => {
          this.editingPerson = Object.assign({}, row, { status: PERSON_STATUS_DEPARTED });
          this.dialogVisible = true;
        })
        .catch(() => {});
    }
  }
};
</script>

<style scoped>
/* 统计卡片：卡片规范（ui.md §7.4）+ 关键数据用主色强调（§1.1 三类允许位置之一）
   三卡等分整行（flex: 1 1 0），左右边界与下方面板严格对齐——不用固定 200px 宽 */
.stat-row {
  display: flex;
  gap: var(--space-4);
  margin-bottom: var(--space-4);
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

/* 图标底：40×40 圆角方块，浅主色底 + 主色图标。面积小（占单卡 1% 出头），
   不占 §1.1 的 10% 红色面积预算；三个图标各自区分卡片，颜色不承载语义 */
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
}

.stat-label {
  margin-top: var(--space-1);
  font-size: var(--text-sm);
  line-height: var(--lh-sm);
  color: var(--color-neutral-500);
}

.filters {
  display: flex;
  align-items: center;
  gap: var(--space-3);
}

.danger-text {
  color: var(--color-danger);
}

/* 批量操作条：primary-50 底 + 已选计数 + 操作（ui.md §7.3） */
.batch-bar {
  display: flex;
  align-items: center;
  gap: var(--space-3);
  margin-bottom: var(--space-3);
  padding: var(--space-2) var(--space-4);
  background-color: var(--color-primary-50);
  border: 1px solid var(--color-primary-200);
  border-radius: var(--radius-md);
}

.batch-count {
  font-size: var(--text-sm);
  line-height: var(--lh-sm);
  font-weight: 500;
  color: var(--color-primary-700);
  font-variant-numeric: tabular-nums;
}
</style>
