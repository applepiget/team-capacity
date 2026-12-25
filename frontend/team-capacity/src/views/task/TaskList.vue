<template>
  <div class="page">
    <h2 class="page-title">任务管理</h2>

    <div class="panel">
      <el-tabs v-model="query.scope" @tab-click="handleScopeChange">
        <el-tab-pane label="全团队" name="all" />
        <el-tab-pane label="我的任务" name="mine" />
      </el-tabs>

      <div class="toolbar">
        <div class="filters">
          <el-select v-model="query.status" multiple collapse-tags placeholder="全部状态" clearable style="width: 200px" @change="handleSearch">
            <el-option v-for="item in statusOptions" :key="item.value" :label="item.label" :value="item.value" />
          </el-select>
          <el-date-picker
            v-model="query.milestoneMonth"
            type="month"
            value-format="yyyy-MM"
            placeholder="里程碑月份"
            clearable
            style="width: 160px"
            @change="handleSearch"
          />
          <el-select v-model="query.versionDesc" clearable placeholder="版本情况" style="width: 140px" @change="handleSearch">
            <el-option v-for="item in versionDescOptions" :key="item.value" :label="item.label" :value="item.value" />
          </el-select>
          <el-select v-model="query.ownerPersonId" filterable clearable placeholder="负责人" style="width: 150px" @change="handleSearch">
            <el-option v-for="person in personOptions" :key="person.personId" :label="person.personName" :value="person.personId" />
          </el-select>
          <el-select v-model="query.personId" filterable clearable placeholder="参与人" style="width: 150px" @change="handleSearch">
            <el-option v-for="person in personOptions" :key="person.personId" :label="person.personName" :value="person.personId" />
          </el-select>
          <el-input
            v-model="query.keyword"
            placeholder="按任务名/编号搜索"
            clearable
            style="width: 200px"
            @keyup.enter.native="handleSearch"
            @clear="handleSearch"
          />
          <el-button type="primary" @click="handleSearch">查询</el-button>
        </div>
        <div class="toolbar-actions">
          <!-- 三个交换入口只在系统管理员下渲染；接口本身也挂了 @RequireRole（双重防护，不靠隐藏按钮当权限） -->
          <el-button v-if="canImport" :loading="downloadingTemplate" @click="handleDownloadTemplate">
            模板下载
          </el-button>
          <el-button v-if="canImport" @click="importVisible = true">批量导入</el-button>
          <el-button v-if="canExport" :loading="exporting" @click="handleExport">导出</el-button>
          <el-button v-if="canCreate" type="primary" @click="handleCreate">新建任务</el-button>
        </div>
      </div>

      <!--
        批量操作条（ui.md §7.3）：选中 ≥1 行后浮出，primary-50 底 + "已选 N 项" + 操作，不用弹窗。
        仅系统管理员可见：批量删除/编辑接口挂了 @RequireRole(MANAGER)，对成员展示只会点了报 1003。
      -->
      <div v-if="(canBatchEdit || canBatchDelete) && selected.length" class="batch-bar">
        <span class="batch-count">已选 {{ selected.length }} 项</span>
        <el-button v-if="canBatchEdit" size="small" @click="batchEditVisible = true">批量编辑</el-button>
        <el-button v-if="canBatchDelete" size="small" type="danger" plain :loading="batchDeleting" :disabled="batchSaving" @click="handleBatchDelete">
          批量删除
        </el-button>
        <el-button size="small" type="text" @click="clearSelection">取消选择</el-button>
      </div>

      <!--
        列宽刻意收紧：10 列在 1090px 视口下放不下，操作列必须 fixed="right" 才能在横向滚动时
        始终可点。曾因操作列被挤出可视区导致「看得见任务、点不到编辑」。
        编号列进来后横向滚动变成必然：编号（148）+ 名称（≥170）都是不可压缩的文本，
        宁可滚动，也不把编号塞进任务名单元格里做成「编号 + 名称」两行——那会让每行高度不定。
        多选列只在系统管理员下出现（v-if）：成员不需要勾选框，也不该看到批量入口。
      -->
      <el-table
        ref="table"
        v-loading="loading && rows.length > 0"
        :data="rows"
        border
        :row-class-name="rowClassName"
        @selection-change="handleSelectionChange"
      >
        <template slot="empty">
          <table-empty
            :loading="loading"
            :error="loadError"
            error-title="任务列表加载失败"
            empty-text="暂无任务"
            empty-hint="当前筛选条件下没有任务，可清空条件、切换页签或新建一条任务。"
            action-text="新建任务"
            :show-action="canCreate"
            @retry="load"
            @action="handleCreate"
          />
        </template>
        <el-table-column v-if="canBatchEdit || canBatchDelete" type="selection" width="44" />
        <!--
          任务编号列：宽 148px 刚好放下 RW-20261207-001（16 字符 × 约 7px）。
          用 tabular-nums 让 0/1/8 等数字等宽，多行编号竖排时右端能对齐。
          编号改为手工录入/模板提供（旧数据可能为空，显示「—」兜底），创建后不可修改，
          不做成链接——它不该是进入详情的入口，入口只有一个（任务名称）。
        -->
        <el-table-column label="任务编号" width="132" show-overflow-tooltip>
          <template slot-scope="scope">
            <span class="task-no">{{ scope.row.taskNo || '—' }}</span>
          </template>
        </el-table-column>
        <!--
          任务名称列：一行一个任务（需求项在任务详情中展示，列表不再展示需求项）。
          任务名称点击进详情，最多 2 行截断，悬停浮层展示完整任务名称。
        -->
        <!-- 宽 222：双列排序时右侧两列各有排序序号胶囊，这里让出宽度保持整表 1440 视口不横向滚动 -->
        <el-table-column label="任务名称" min-width="222">
          <template slot-scope="scope">
            <el-tooltip placement="top-start" effect="light" popper-class="task-name-tip">
              <div slot="content" class="task-tip">
                <div class="task-tip-label">任务名称</div>
                <div class="task-tip-text">{{ scope.row.taskName }}</div>
              </div>
              <div class="task-cell">
                <button type="button" class="task-link" @click="goDetail(scope.row)">
                  <span class="task-link-text">{{ scope.row.taskName }}</span>
                </button>
              </div>
            </el-tooltip>
          </template>
        </el-table-column>
        <!-- 120px：状态里最长的是「已交付正式版」6 个字，110px 会把 tag 右框切掉 -->
        <el-table-column label="状态" width="118">
          <template slot-scope="scope">
            <!-- 当天临界点：单个标签替换文案并升级为高亮实心胶囊（品牌主色 + 里程碑旗帜图标），
                 非当天维持普通状态标签；筛选、导出仍按真实 status/statusDesc -->
            <el-tag v-if="scope.row.statusHint" class="status-tag--today" size="small">
              <app-icon name="flag" :size="16" />
              <span>{{ scope.row.statusHint }}</span>
            </el-tag>
            <el-tag v-else :type="statusTag(scope.row.status)" size="small">{{ scope.row.statusDesc }}</el-tag>
          </template>
        </el-table-column>
        <!--
          排序由后端完成，表头用自定义插槽展示多列排序状态：
          点击列头按 升序 → 降序 → 取消 循环；再点另一列会叠加为第二排序（序号 1/2 标识先后）。
          不用 el-table 自带 sortable：它只支持单列排序且会自动清除上一列的排序状态。
        -->
        <!-- 宽 132：5 字表头 + 排序箭头 + 双列排序序号胶囊（16px）一行放下不折行，不再把表头撑成两行 -->
        <el-table-column prop="workload" label="开发工作量" width="132" show-overflow-tooltip>
          <template slot="header" slot-scope="headerScope">
            <span
              class="sort-head"
              :class="{ 'is-active': sortIndex('workload') >= 0 }"
              role="button"
              tabindex="0"
              title="点击切换升序 / 降序 / 取消；再点另一列可叠加为第二排序"
              @click="toggleSort('workload')"
              @keydown.enter.prevent="toggleSort('workload')"
              @keydown.space.prevent="toggleSort('workload')"
            >
              <span>开发工作量</span>
              <!-- 常驻上下双箭头（SVG 固定宽高，避免 CSS 三角在 flex 中被压成 0 宽而错位）：未排序灰色，激活方向主色 -->
              <svg class="sort-cares" viewBox="0 0 8 12" width="8" height="12" aria-hidden="true">
                <path class="sort-caret-asc" :class="{ 'is-on': sortOrderOf('workload') === 'asc' }" d="M4 0.5L7.5 5H0.5Z" />
                <path class="sort-caret-desc" :class="{ 'is-on': sortOrderOf('workload') === 'desc' }" d="M4 11.5L0.5 7H7.5Z" />
              </svg>
              <em v-if="sortIndex('workload') >= 0 && sorts.length > 1" class="sort-rank">{{ sortIndex('workload') + 1 }}</em>
            </span>
          </template>
          <!-- 列表「开发工作量」列 = 功能 + 非功能 + 管控（后端 devWorkload 计算），不直接取总工作量 -->
          <template slot-scope="scope">{{ scope.row.devWorkload !== null && scope.row.devWorkload !== undefined ? scope.row.devWorkload + ' 人天' : '—' }}</template>
        </el-table-column>
        <!-- 投产时间：替代原「计划区间」列展示；日期已由后端格式化 yyyy-MM-dd；支持与工作量组合排序
             宽 118：4 字表头 + 箭头 + 序号胶囊一行放下不折行 -->
        <el-table-column prop="prodDate" label="投产时间" width="118">
          <template slot="header" slot-scope="headerScope">
            <span
              class="sort-head"
              :class="{ 'is-active': sortIndex('prodDate') >= 0 }"
              role="button"
              tabindex="0"
              title="点击切换升序 / 降序 / 取消；再点另一列可叠加为第二排序"
              @click="toggleSort('prodDate')"
              @keydown.enter.prevent="toggleSort('prodDate')"
              @keydown.space.prevent="toggleSort('prodDate')"
            >
              <span>投产时间</span>
              <!-- 常驻上下双箭头（SVG 固定宽高，避免 CSS 三角在 flex 中被压成 0 宽而错位）：未排序灰色，激活方向主色 -->
              <svg class="sort-cares" viewBox="0 0 8 12" width="8" height="12" aria-hidden="true">
                <path class="sort-caret-asc" :class="{ 'is-on': sortOrderOf('prodDate') === 'asc' }" d="M4 0.5L7.5 5H0.5Z" />
                <path class="sort-caret-desc" :class="{ 'is-on': sortOrderOf('prodDate') === 'desc' }" d="M4 11.5L0.5 7H7.5Z" />
              </svg>
              <em v-if="sortIndex('prodDate') >= 0 && sorts.length > 1" class="sort-rank">{{ sortIndex('prodDate') + 1 }}</em>
            </span>
          </template>
          <template slot-scope="scope">
            <span class="num">{{ scope.row.prodDate || '—' }}</span>
          </template>
        </el-table-column>
        <el-table-column label="负责人" width="62" show-overflow-tooltip>
          <template slot-scope="scope">{{ scope.row.ownerPersonName || '—' }}</template>
        </el-table-column>
        <el-table-column label="参与人" min-width="84" show-overflow-tooltip>
          <template slot-scope="scope">
            <span>{{ memberNames(scope.row) }}</span>
          </template>
        </el-table-column>
        <!--
          去掉「更新时间」列：被 fixed 操作列遮住的恰好是它，露出半截「更新时」反而更脏。
          详情页有完整时间，列表默认又按它倒序，用户能感知「最近更新的在上面」，边际价值最低。
        -->
        <el-table-column label="操作" width="170" fixed="right">
          <template slot-scope="scope">
            <!-- 详情/编辑默认中性深灰，hover 才用主色；只有「删除」保留危险色，减少整屏红色面积 -->
            <el-button type="text" class="op-btn" @click="goDetail(scope.row)">详情</el-button>
            <el-button v-if="canEditRow(scope.row)" type="text" class="op-btn" @click="handleEdit(scope.row)">编辑</el-button>
            <el-button v-if="canDelete" type="text" class="danger-text" @click="handleDelete(scope.row)">删除</el-button>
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

    <task-form-dialog :visible="dialogVisible" :task="editingTask" @close="dialogVisible = false" @saved="handleSaved" />
    <!-- 导入成功即刷新列表：用户导入后最想看的是「列表里有没有」 -->
    <task-import-dialog :visible.sync="importVisible" @imported="handleImported" />
    <batch-edit-dialog
      :visible="batchEditVisible"
      title="批量编辑任务"
      :count="selected.length"
      :fields="batchFields"
      :saving="batchSaving"
      @close="batchEditVisible = false"
      @submit="handleBatchEditSubmit"
    />
  </div>
</template>

<script>
import {
  batchDeleteTasks,
  batchUpdateTasks,
  deleteTask,
  listTask
} from '@/api/taskApi';
import { listPerson } from '@/api/personApi';
import { downloadTaskExport, downloadTaskTemplate } from '@/api/exchangeApi';
import { CODE_SUCCESS, PERM } from '@/constants';
import { TASK_BATCH_FIELDS, TASK_STATUS_FILTER_OPTIONS, VERSION_DESC_OPTIONS, statusTag } from '@/constants/task';
import { notifyBatchResult } from '@/utils/batchResult';
import BatchEditDialog from '@/components/BatchEditDialog.vue';
import TableEmpty from '@/components/TableEmpty.vue';
import TaskFormDialog from './TaskFormDialog.vue';
import TaskImportDialog from './TaskImportDialog.vue';

export default {
  name: 'TaskList',
  components: { BatchEditDialog, TableEmpty, TaskFormDialog, TaskImportDialog },
  data() {
    return {
      statusOptions: TASK_STATUS_FILTER_OPTIONS,
      versionDescOptions: VERSION_DESC_OPTIONS,
      // 负责人/参与人筛选下拉：全部人员（含离场，历史任务可能仍关联离场人员）
      personOptions: [],
      // 批量编辑字段配置：与后端 TaskBatchUpdateDTO 一一对应
      batchFields: TASK_BATCH_FIELDS,
      rows: [],
      total: 0,
      loading: false,
      // 非空即表格进入错误态
      loadError: '',
      query: {
        scope: 'all',
        status: [],
        milestoneMonth: '',
        // 按版本情况筛选：有版本 / 仅配合测试
        versionDesc: '',
        // 按负责人筛选（team_task.owner_person_id）
        ownerPersonId: '',
        // 按参与人筛选（成员关系表，负责人也算参与人）
        personId: '',
        keyword: '',
        pageNo: 1,
        pageSize: 20
      },
      // 表头多列排序：按点击顺序排列，最多两列（开发工作量 / 投产时间）；空数组 = 默认按最近更新倒序
      sorts: [],
      dialogVisible: false,
      // 初始值给空对象而不是 null：组件 prop 的 default 只在「不传」时生效，
      // 写 :task="null" 会绕过 default 把 null 送进子组件
      editingTask: {},
      // M-06 交换入口的状态：三个按钮各自 loading，避免「点了没反应又点一次」
      importVisible: false,
      downloadingTemplate: false,
      exporting: false,
      // 批量操作状态：selected 为当前勾选行，*ing 为接口进行中（按钮 loading/禁用）
      selected: [],
      batchEditVisible: false,
      batchSaving: false,
      batchDeleting: false
    };
  },
  computed: {
    canCreate() {
      return this.$store.getters.hasPermission(PERM.TASK_CREATE);
    },
    canImport() {
      return this.$store.getters.hasPermission(PERM.EXCHANGE_IMPORT);
    },
    canExport() {
      return this.$store.getters.hasPermission(PERM.EXCHANGE_EXPORT);
    },
    canBatchEdit() {
      return this.$store.getters.hasPermission(PERM.TASK_UPDATE);
    },
    canBatchDelete() {
      return this.$store.getters.hasPermission(PERM.TASK_DELETE);
    },
    canDelete() {
      return this.$store.getters.hasPermission(PERM.TASK_DELETE);
    },
    myPersonId() {
      const user = this.$store.getters.userInfo || {};
      return user.personId || '';
    }
  },
  created() {
    this.loadPersons();
    this.load();
  },
  methods: {
    statusTag,
    loadPersons() {
      listPerson({ pageNo: 1, pageSize: 100, sortBy: 'personName', sortOrder: 'asc' })
        .then(res => {
          if (res.code === CODE_SUCCESS) {
            this.personOptions = (res.data && res.data.list) || [];
          }
        })
        .catch(() => {});
    },
    load() {
      this.loading = true;
      this.loadError = '';
      const params = Object.assign({}, this.query, this.sortParams());
      // 空数组会被后端当成「不限」，但传 null 更明确
      params.status = params.status && params.status.length ? params.status : null;
      params.milestoneMonth = params.milestoneMonth || '';
      listTask(params)
        .then(res => {
          if (res.code === CODE_SUCCESS) {
            this.rows = res.data.list || [];
            this.total = res.data.total || 0;
            // 列表刷新后行对象已整体替换，旧勾选不再有效：清空选中，避免对旧 ID 批量操作
            this.clearSelection();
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
    memberNames(row) {
      return (row.members || []).map(item => item.personName).join('、') || '—';
    },
    /**
     * 勾选行的行样式：浅主色底 + 左侧主色竖条（ui.md §7.3「行选中」）。
     * element-ui 2.4 的勾选不会给 tr 加类名，只能靠 row-class-name 自己标。
     */
    rowClassName({ row }) {
      const selected = this.selected.some(item => item.taskId === row.taskId);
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
     * 批量删除：先二次确认，超过 100 条按 ui.md §7.7 要求输入「删除」确认。
     * 接口允许部分成功，结果统一交给 notifyBatchResult 呈现（全成功 toast / 有失败弹窗列明细）。
     */
    handleBatchDelete() {
      const count = this.selected.length;
      if (!count) {
        return;
      }
      const taskIds = this.selected.map(item => item.taskId);
      const confirm = count > 100
        ? this.$prompt(
          '即将删除 ' + count + ' 条任务，删除后不可恢复。请输入「删除」以确认。',
          '批量删除确认',
          {
            type: 'warning',
            inputPattern: /^删除$/,
            inputErrorMessage: '请输入「删除」两个字',
            confirmButtonText: '确认删除'
          }
        )
        : this.$confirm(
          '确认删除选中的 ' + count + ' 条任务？删除后不可恢复。',
          '批量删除确认',
          { type: 'warning', confirmButtonText: '确认删除' }
        );
      confirm
        .then(() => {
          this.batchDeleting = true;
          return batchDeleteTasks({ taskIds })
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
                  this.load();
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
      const params = Object.assign({ taskIds: this.selected.map(item => item.taskId) }, payload);
      this.batchSaving = true;
      batchUpdateTasks(params)
        .then(res => {
          if (res.code === CODE_SUCCESS) {
            const data = res.data || {};
            notifyBatchResult(this, data, '编辑');
            this.batchEditVisible = false;
            if ((data.successCount || 0) > 0) {
              this.clearSelection();
              this.load();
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
    /**
     * 下载导入模板。
     * 模板由后端生成而不是前端放静态文件：表头必须与解析器认的列名逐字相同，
     * 两处各存一份会出现「按模板填完却报缺列」——这种错只在用户手里发生。
     */
    handleDownloadTemplate() {
      this.downloadingTemplate = true;
      downloadTaskTemplate()
        .catch(err => {
          this.$message.error((err && err.message) || '模板下载失败，请稍后重试');
        })
        .then(() => {
          this.downloadingTemplate = false;
        });
    },
    /**
     * 导出当前筛选结果。
     * 刻意不传 pageNo/pageSize：导出是「整个筛选结果」，不是「当前这一页」。
     */
    handleExport() {
      this.exporting = true;
      const params = Object.assign({}, this.query, this.sortParams());
      delete params.pageNo;
      delete params.pageSize;
      params.status = params.status && params.status.length ? params.status : null;
      params.milestoneMonth = params.milestoneMonth || '';
      downloadTaskExport(params)
        .catch(err => {
          this.$message.error((err && err.message) || '导出失败，请稍后重试');
        })
        .then(() => {
          this.exporting = false;
        });
    },
    /**
     * 导入成功回调：回到第一页刷新，让新导入的任务立即可见。
     * 不回第一页的话，用户停在末页会以为「导入没生效」。
     */
    handleImported() {
      this.query.pageNo = 1;
      this.load();
    },
    /**
     * 是否为任务负责人：负责人本人（成员角色）可编辑其所负责的任务（后端 update 同口径校验）
     * @param {Object} row 任务行
     * @returns {boolean} true 表示当前登录人是该任务负责人
     */
    isOwner(row) {
      return !!this.myPersonId && row.ownerPersonId === this.myPersonId;
    },
    /**
     * 行内「编辑」按钮可见性：需 task:update，且数据范围 ALL 或本人为该任务负责人
     * @param {Object} row 任务行
     * @returns {boolean} 是否显示编辑按钮
     */
    canEditRow(row) {
      if (!this.$store.getters.hasPermission(PERM.TASK_UPDATE)) {
        return false;
      }
      return this.$store.getters.hasDataScopeAll || this.isOwner(row);
    },
    handleScopeChange() {
      this.query.pageNo = 1;
      this.load();
    },
    handleSearch() {
      this.query.pageNo = 1;
      this.load();
    },
    /**
     * 排序参数：第一列 → sortBy/sortOrder，第二列 → secondSortBy/secondSortOrder；
     * 没有选中排序时回到默认「最近更新倒序」。
     * @returns {Object} 后端排序入参
     */
    sortParams() {
      const params = { sortBy: 'updatedAt', sortOrder: 'desc' };
      if (this.sorts.length > 0) {
        params.sortBy = this.sorts[0].prop;
        params.sortOrder = this.sorts[0].order;
      }
      if (this.sorts.length > 1) {
        params.secondSortBy = this.sorts[1].prop;
        params.secondSortOrder = this.sorts[1].order;
      }
      return params;
    },
    /**
     * 某列在当前排序中的位置（从 0 开始，-1 表示未参与排序）。
     * @param {string} prop 列字段
     * @returns {number} 位置
     */
    sortIndex(prop) {
      return this.sorts.findIndex(item => item.prop === prop);
    },
    /**
     * 某列当前的排序方向。
     * @param {string} prop 列字段
     * @returns {string} asc / desc / ''
     */
    sortOrderOf(prop) {
      const index = this.sortIndex(prop);
      return index >= 0 ? this.sorts[index].order : '';
    },
    /**
     * 点击排序表头：未排序 → 加入（升序）；已排序 → 切换升序/降序；再次点击 → 移除。
     * 最多保留两列（工作量 + 投产时间），第三列会替换原第二列。
     * 排序交给后端在分页前完成，不能只排当前页，否则翻页后顺序就不成立。
     * @param {string} prop 列字段
     */
    toggleSort(prop) {
      const index = this.sortIndex(prop);
      if (index >= 0) {
        if (this.sorts[index].order === 'asc') {
          this.sorts[index].order = 'desc';
        } else {
          this.sorts.splice(index, 1);
        }
      } else if (this.sorts.length < 2) {
        this.sorts.push({ prop, order: 'asc' });
      } else {
        this.sorts.splice(1, 1, { prop, order: 'asc' });
      }
      this.query.pageNo = 1;
      this.load();
    },
    handlePageChange(pageNo) {
      this.query.pageNo = pageNo;
      this.load();
    },
    handleSizeChange(pageSize) {
      this.query.pageSize = pageSize;
      this.query.pageNo = 1;
      this.load();
    },
    handleCreate() {
      this.editingTask = {};
      this.dialogVisible = true;
    },
    handleEdit(row) {
      this.editingTask = row;
      this.dialogVisible = true;
    },
    handleSaved() {
      this.dialogVisible = false;
      this.load();
    },
    goDetail(row) {
      this.$router.push('/task/detail/' + row.taskId);
    },
    handleDelete(row) {
      this.$confirm('删除后任务将从列表移除，参与关系一并清除，不可恢复。确认删除「' + row.taskName + '」？', '删除确认', {
        type: 'warning',
        confirmButtonText: '确认删除'
      })
        .then(() => {
          deleteTask({ taskId: row.taskId })
            .then(res => {
              if (res.code === CODE_SUCCESS) {
                this.$message.success('已删除');
                // 删掉当前页最后一条时回退一页，避免停在空页
                if (this.rows.length === 1 && this.query.pageNo > 1) {
                  this.query.pageNo -= 1;
                }
                this.load();
              } else {
                this.$message.error(res.msg || '删除失败');
              }
            })
            .catch(() => {});
        })
        .catch(() => {});
    }
  }
};
</script>

<style scoped>
/*
 * 任务名称列：一行一个任务（需求项在详情页展示），任务名称为品牌主色加粗链接，最多 2 行截断；
 * 悬停整格由 el-tooltip 浮层给出完整任务名称。
 *
 * 为什么用原生 <button> 而不是 el-button type="text"：主题里 .el-button--text:hover 带
 * primary-50 底色块（还带 1px transparent 边框参与盒模型），这里要的是纯文字链接。
 * hover 不再放大字号：多行截断下放大字号会改变换行点导致行数抖动，改为颜色加深 + 下划线。
 */
.task-cell {
  min-width: 0;
}

.task-link {
  /* 原生 button 的默认外观全部清零：这里要的是文字，不是控件 */
  display: block;
  width: 100%;
  padding: 0;
  border: 0;
  background: none;
  font-family: inherit;
  text-align: left;
  cursor: pointer;
}

.task-link-text {
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
  font-size: var(--text-body);
  line-height: var(--lh-body);
  /* 任务名称保持品牌主色（用户确认恢复红色），hover/focus 加深 + 下划线作为可点反馈 */
  font-weight: 600;
  color: var(--color-primary-600);
  white-space: normal;
  word-break: break-word;
  transition: color var(--duration-fast) var(--ease-standard);
}

/* 表头排序：整块可点，激活态用主色 + 箭头 + 序号标识多列顺序。
 * nowrap 必须加：双列排序时表头会多出序号胶囊，若允许折行，
 * 「开发工作量 / 投产时间」会被拆成两行并把整行表头撑高、与表体错位。 */
.sort-head {
  display: inline-flex;
  align-items: center;
  gap: var(--space-1);
  white-space: nowrap;
  cursor: pointer;
  user-select: none;
  color: inherit;
}

.sort-head:hover,
.sort-head:focus {
  color: var(--color-primary-600);
  outline: none;
}

.sort-head.is-active {
  color: var(--color-primary-600);
  font-weight: 600;
}

/* 常驻上下双箭头：SVG 固定尺寸，不依赖 CSS 边框三角（避免 flex 压缩成 0 宽） */
.sort-cares {
  flex: 0 0 auto;
  display: inline-block;
  width: 8px;
  height: 12px;
  font-size: 0;
  line-height: 0;
}

.sort-caret-asc,
.sort-caret-desc {
  fill: var(--color-neutral-500);
}

.sort-caret-asc.is-on,
.sort-caret-desc.is-on {
  fill: var(--color-primary-600);
}

.sort-head:hover .sort-caret-asc,
.sort-head:focus .sort-caret-asc,
.sort-head:hover .sort-caret-desc,
.sort-head:focus .sort-caret-desc {
  fill: var(--color-primary-400);
}

.sort-head:hover .sort-caret-asc.is-on,
.sort-head:focus .sort-caret-asc.is-on {
  fill: var(--color-primary-600);
}

.sort-head:hover .sort-caret-desc.is-on,
.sort-head:focus .sort-caret-desc.is-on {
  fill: var(--color-primary-600);
}

.sort-rank {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  min-width: 16px;
  height: 16px;
  padding: 0 var(--space-1);
  font-style: normal;
  font-size: var(--text-caption);
  line-height: 1;
  color: var(--color-primary-600);
  background-color: var(--color-primary-50);
  border: 1px solid var(--color-primary-200);
  border-radius: var(--radius-full);
}

/* hover 与 focus 同表现：键盘 Tab 到名称上必须能看出「这里可点」（多行截断下不放大字号，避免行数抖动） */
.task-link:hover .task-link-text,
.task-link:focus .task-link-text {
  color: var(--color-primary-600);
  text-decoration: underline;
}

.task-link:focus {
  outline: none;
}

/* 焦点环只给键盘用户，鼠标点击不出现（:focus-visible 在旧 Chrome 会失效，退回上面的变色） */
.task-link:focus-visible {
  border-radius: var(--radius-sm);
  box-shadow: var(--shadow-focus);
}

.task-no {
  font-variant-numeric: tabular-nums;
  color: var(--color-neutral-500);
}

/* 操作列文字按钮：详情/编辑默认中性深灰，hover/focus 才切主色（删除仍走 .danger-text） */
.op-btn,
.op-btn:hover,
.op-btn:focus {
  font-weight: 400;
}

.op-btn {
  color: var(--color-neutral-700);
}

.op-btn:hover,
.op-btn:focus {
  color: var(--color-primary-600);
}

.filters {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: var(--space-2) var(--space-3);
}

/* 筛选条件增多后工具栏允许换行，避免窄视口下按钮被挤出容器 */
.toolbar {
  flex-wrap: wrap;
  gap: var(--space-2) var(--space-3);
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

<style>
/* 任务 / 需求项悬停浮层：popper 挂在 body 下，scoped 样式命中不到，用 popper-class 限定作用域。
   使用 light 主题（白底 + 细边框 + 轻阴影），与全站浅色卡片风格一致；箭头颜色需同步改为边框色 / 白底。 */
.task-name-tip.el-tooltip__popper {
  max-width: 420px;
  padding: var(--space-3) var(--space-4);
  color: var(--color-neutral-800);
  background-color: #fff;
  border: 1px solid var(--color-neutral-200);
  border-radius: var(--radius-md);
  box-shadow: var(--shadow-md);
}

.task-name-tip.el-tooltip__popper[x-placement^="top"] .popper__arrow {
  border-top-color: var(--color-neutral-200);
}

.task-name-tip.el-tooltip__popper[x-placement^="top"] .popper__arrow::after {
  border-top-color: #fff;
}

.task-name-tip .task-tip-label {
  font-size: var(--text-caption);
  line-height: var(--lh-caption);
  color: var(--color-neutral-500);
}

.task-name-tip .task-tip-text {
  font-size: var(--text-sm);
  line-height: var(--lh-sm);
  color: var(--color-neutral-800);
  word-break: break-word;
}

.task-name-tip .task-tip-text + .task-tip-label {
  margin-top: var(--space-2);
}
</style>
