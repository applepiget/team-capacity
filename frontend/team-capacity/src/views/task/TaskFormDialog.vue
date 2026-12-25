<template>
  <el-dialog
    :title="isEdit ? '编辑任务' : '新建任务'"
    :visible="visible"
    width="800px"
    custom-class="task-form-dialog"
    :close-on-click-modal="false"
    @close="handleClose"
  >
    <!-- 弹窗标题区：图标 + 主标题 + 操作提示，避免长表单一打开就是密集字段 -->
    <template slot="title">
      <div class="dialog-title">
        <span class="dialog-title-icon">
          <app-icon :name="isEdit ? 'edit' : 'plus'" :size="18" />
        </span>
        <div class="dialog-title-text">
          <span class="dialog-title-main">{{ isEdit ? '编辑任务' : '新建任务' }}</span>
          <span class="dialog-title-sub">
            {{ isEdit ? '修改后保存即可生效，任务状态仍由日期自动判定' : '带 * 为必填项；版本情况为「仅配合测试」时可不指定负责人与参与人' }}
          </span>
        </div>
      </div>
    </template>

    <el-form
      ref="form"
      :model="form"
      :rules="rules"
      label-position="top"
      size="small"
      class="task-form"
    >
      <!-- ============ 核心信息 ============ -->
      <section class="form-card">
        <div class="card-head">
          <span class="card-icon"><app-icon name="task" :size="16" /></span>
          <div class="card-head-text">
            <span class="card-title">核心信息</span>
            <span class="card-desc">任务的基础标识（需求项在下方单独维护）</span>
          </div>
        </div>
        <div class="field-grid cols-3">
          <el-form-item label="任务编号" prop="taskNo">
            <!-- 手工录入（或导入模板提供），创建后不可修改：编辑态只读 -->
            <el-input
              v-model="form.taskNo"
              maxlength="24"
              :disabled="isEdit"
              placeholder="必填"
            />
            <div v-if="isEdit" class="hint">任务编号创建后不可修改</div>
          </el-form-item>
          <el-form-item label="任务名称" prop="taskName">
            <el-input v-model="form.taskName" maxlength="100" placeholder="必填" />
          </el-form-item>
          <el-form-item label="版本情况" prop="versionDesc">
            <el-select v-model="form.versionDesc" placeholder="必填，请选择" style="width: 100%">
              <el-option
                v-for="item in versionDescOptions"
                :key="item.value"
                :label="item.label"
                :value="item.value"
              />
            </el-select>
          </el-form-item>
          <el-form-item label="任务分类" prop="taskCategory">
            <el-input v-model="form.taskCategory" maxlength="32" placeholder="选填" />
          </el-form-item>
          <el-form-item label="任务类型" prop="taskType">
            <el-input v-model="form.taskType" maxlength="32" placeholder="选填" />
          </el-form-item>
        </div>
      </section>

      <!-- ============ 归属与版本信息 ============ -->
      <section class="form-card">
        <div class="card-head">
          <span class="card-icon"><app-icon name="config" :size="16" /></span>
          <div class="card-head-text">
            <span class="card-title">归属与版本信息</span>
            <span class="card-desc">任务单状态、批次与部门归属，均为选填</span>
          </div>
        </div>
        <div class="field-grid cols-3">
          <el-form-item label="任务单状态" prop="taskSheetStatus">
            <el-input v-model="form.taskSheetStatus" maxlength="32" placeholder="选填，如 归档" />
          </el-form-item>
          <el-form-item label="拟定批次" prop="plannedBatch">
            <el-input v-model="form.plannedBatch" maxlength="50" placeholder="选填" />
          </el-form-item>
          <el-form-item label="软件中心需求编号" prop="softwareCenterReqNo">
            <el-input v-model="form.softwareCenterReqNo" maxlength="64" placeholder="选填" />
          </el-form-item>
          <el-form-item label="牵头部门" prop="leadDeptName">
            <el-input v-model="form.leadDeptName" maxlength="100" placeholder="选填" />
          </el-form-item>
          <el-form-item label="牵头产品" prop="leadProductName">
            <el-input v-model="form.leadProductName" maxlength="100" placeholder="选填" />
          </el-form-item>
          <el-form-item label="实施部门名称" prop="implDeptName">
            <el-input v-model="form.implDeptName" maxlength="100" placeholder="选填" />
          </el-form-item>
          <el-form-item label="实施团队名称" prop="implTeamName">
            <el-input v-model="form.implTeamName" maxlength="100" placeholder="选填" />
          </el-form-item>
          <el-form-item label="产品英文名称" prop="productEnName">
            <el-input v-model="form.productEnName" maxlength="100" placeholder="选填" />
          </el-form-item>
        </div>
      </section>

      <!-- ============ 进度与里程碑 ============ -->
      <section class="form-card">
        <div class="card-head">
          <span class="card-icon"><app-icon name="calendar" :size="16" /></span>
          <div class="card-head-text">
            <span class="card-title">进度与里程碑</span>
            <span class="card-desc">按时间顺序填写，任务状态将按这些日期自动判定</span>
          </div>
        </div>
        <div class="field-grid cols-5">
          <el-form-item label="计划开始日期（选填）" prop="planStartDate">
            <el-date-picker
              v-model="form.planStartDate"
              type="date"
              value-format="yyyy-MM-dd"
              placeholder="开始日期"
              style="width: 100%"
            />
          </el-form-item>
          <el-form-item label="计划结束日期（选填）" prop="planEndDate">
            <el-date-picker
              v-model="form.planEndDate"
              type="date"
              value-format="yyyy-MM-dd"
              placeholder="结束日期"
              style="width: 100%"
            />
          </el-form-item>
          <el-form-item label="测试版本时间" prop="ftDate">
            <el-date-picker
              v-model="form.ftDate"
              type="date"
              value-format="yyyy-MM-dd"
              placeholder="测试版本"
              style="width: 100%"
            />
          </el-form-item>
          <el-form-item label="正式版本时间" prop="releaseDate">
            <el-date-picker
              v-model="form.releaseDate"
              type="date"
              value-format="yyyy-MM-dd"
              placeholder="正式版本"
              style="width: 100%"
            />
          </el-form-item>
          <el-form-item label="投产时间" prop="prodDate">
            <el-date-picker
              v-model="form.prodDate"
              type="date"
              value-format="yyyy-MM-dd"
              placeholder="投产日期"
              style="width: 100%"
            />
          </el-form-item>
        </div>
        <p class="card-hint">
          计划起止日期选填，不影响产能核算；未填时测试版本时间前按开发中处理。须满足 测试版本时间 ≤ 正式版本时间 ≤ 投产时间
        </p>
      </section>

      <!-- ============ 需求项与工作量 ============ -->
      <section class="form-card">
        <div class="card-head">
          <span class="card-icon"><app-icon name="capacity" :size="16" /></span>
          <div class="card-head-text">
            <span class="card-title">需求项与工作量</span>
            <span class="card-desc">至少 1 个需求项；任务总工作量与开发工作量由需求项自动合计，不可直接填写</span>
          </div>
          <el-button class="item-add-btn" size="mini" type="primary" plain @click="addItem">添加需求项</el-button>
        </div>
        <div v-for="(item, idx) in form.items" :key="item.rowKey" class="item-card">
          <div class="item-head">
            <span class="item-index">需求项 {{ idx + 1 }}</span>
            <el-button
              v-if="form.items.length > 1"
              type="text"
              class="item-remove"
              @click="removeItem(idx)"
            >删除</el-button>
          </div>
          <div class="field-grid cols-3">
            <el-form-item label="需求项名称" required>
              <el-input v-model="item.itemName" maxlength="200" placeholder="必填" />
            </el-form-item>
            <el-form-item label="总工作量（人天）" required>
              <div class="inline-control">
                <el-input-number
                  v-model="item.workload"
                  :min="0"
                  :max="9999.9"
                  :step="0.5"
                  :precision="1"
                />
                <span class="unit">人天</span>
              </div>
            </el-form-item>
            <el-form-item label="功能点数">
              <el-input v-model="item.functionPoint" maxlength="12" placeholder="选填" />
            </el-form-item>
          </div>
          <p class="sub-title">明细工作量（人天，选填；其中功能 + 非功能 + 管控 = 该需求项开发工作量）</p>
          <div class="field-grid cols-5">
            <el-form-item v-for="field in detailWorkloadFields" :key="field.key" :label="field.label">
              <el-input v-model="item[field.key]" maxlength="12" placeholder="选填" />
            </el-form-item>
          </div>
        </div>
        <div class="item-total">
          <span>任务总工作量合计：<strong>{{ totalWorkload }}</strong> 人天</span>
          <span>任务开发工作量合计：<strong>{{ totalDevWorkload }}</strong> 人天</span>
        </div>
        <p class="card-hint">
          需求项名称必填且同一任务下不可重复；总工作量范围 0 ~ 9999.9（可为 0）、0.5 步进；明细工作量为非负数、最多 1 位小数，功能点最多 2 位小数
        </p>
      </section>

      <!-- ============ 参与人与描述 ============ -->
      <section class="form-card">
        <div class="card-head">
          <span class="card-icon"><app-icon name="people" :size="16" /></span>
          <div class="card-head-text">
            <span class="card-title">参与人与描述</span>
            <span class="card-desc">{{ isJointTest ? '当前版本情况为「仅配合测试」，负责人与参与人可留空' : '至少选择 1 名参与人，并指定 1 名负责人' }}</span>
          </div>
        </div>
        <div class="field-grid">
          <el-form-item label="参与人" prop="members" class="field-full">
            <member-selector v-model="form.members" :persons="persons" :optional="isJointTest" />
          </el-form-item>
          <el-form-item label="任务描述" prop="description" class="field-full">
            <el-input
              v-model="form.description"
              type="textarea"
              :rows="3"
              maxlength="1000"
              show-word-limit
              placeholder="选填，补充任务背景、交付要求等"
            />
          </el-form-item>
        </div>
      </section>
    </el-form>

    <span slot="footer" class="dialog-footer">
      <el-button size="small" @click="handleClose">取消</el-button>
      <el-button size="small" type="primary" :loading="saving" @click="handleSubmit">
        {{ isEdit ? '保存修改' : '创建任务' }}
      </el-button>
    </span>
  </el-dialog>
</template>

<script>
import { createTask, updateTask } from '@/api/taskApi';
import { listPerson } from '@/api/personApi';
import { CODE_SUCCESS } from '@/constants';
import { VERSION_DESC_OPTIONS } from '@/constants/task';
import { requiredRule, maxLengthRule } from '@/utils/formValidators';
import MemberSelector from '@/components/MemberSelector.vue';

/** 任务级文本字段（提交前统一 trim） */
const TEXT_FIELDS = [
  'taskCategory',
  'taskType',
  'softwareCenterReqNo',
  'leadDeptName',
  'leadProductName',
  'plannedBatch',
  'taskSheetStatus',
  'productEnName',
  'versionDesc',
  'implDeptName',
  'implTeamName'
];

/**
 * 需求项明细工作量字段：与 team_task_item 的 DECIMAL(8,1) 列一一对应。
 * 表单里用字符串输入（便于留空），提交时转成数字或 null。
 */
const DETAIL_WORKLOAD_FIELDS = [
  { key: 'funcWorkload', label: '功能工作量' },
  { key: 'nonFuncWorkload', label: '非功能工作量' },
  { key: 'controlWorkload', label: '管控工作量' },
  { key: 'vendorFuncWorkload', label: '厂商功能工作量' },
  { key: 'vendorNonFuncWorkload', label: '厂商非功能工作量' },
  { key: 'branchFuncWorkload', label: '分行功能工作量' },
  { key: 'branchNonFuncWorkload', label: '分行非功能工作量' },
  { key: 'funcTestWorkload', label: '功能测试工作量' },
  { key: 'nonFuncTestWorkload', label: '非功能测试工作量' },
  { key: 'perfTestWorkload', label: '性能测试工作量' }
];

/** 需求项内所有选填数值字段（含功能点数），提交时统一做字符串 → 数字转换 */
const OPTIONAL_NUMERIC_FIELDS = DETAIL_WORKLOAD_FIELDS.map(item => item.key).concat(['functionPoint']);

const DETAIL_WORKLOAD_MAX = 9999999.9;
const FUNCTION_POINT_MAX = 99999999.99;

/** 需求项行唯一 key（仅用于 v-for 稳定渲染，不提交后端） */
let itemRowSeq = 0;

/** 新建一行空白需求项 */
function newItemRow() {
  const row = {
    rowKey: ++itemRowSeq,
    itemId: '',
    itemName: '',
    workload: 1,
    functionPoint: ''
  };
  DETAIL_WORKLOAD_FIELDS.forEach(field => {
    row[field.key] = '';
  });
  return row;
}

function emptyForm() {
  const form = {
    taskNo: '',
    taskName: '',
    planStartDate: '',
    planEndDate: '',
    ftDate: '',
    releaseDate: '',
    prodDate: '',
    description: '',
    members: [],
    items: [newItemRow()]
  };
  TEXT_FIELDS.forEach(key => {
    form[key] = '';
  });
  return form;
}

/** 数值字段中文名（校验提示用） */
function numericFieldLabel(key) {
  if (key === 'functionPoint') {
    return '功能点数';
  }
  const found = DETAIL_WORKLOAD_FIELDS.find(item => item.key === key);
  return found ? found.label : key;
}

/** 保留 1 位小数的展示文本 */
function formatOne(value) {
  return (Math.round((Number(value) || 0) * 10) / 10).toFixed(1);
}

export default {
  name: 'TaskFormDialog',
  components: { MemberSelector },
  props: {
    visible: {
      type: Boolean,
      default: false
    },
    // 编辑时传入列表行的 TaskVO（含 version 与 members）
    task: {
      type: Object,
      default: null
    }
  },
  data() {
    const rules = {
      taskNo: [
        requiredRule('任务编号不能为空', { trigger: 'blur', whitespace: true }),
        maxLengthRule(24, '任务编号不能超过 24 个字符')
      ],
      taskName: [
        requiredRule('任务名称不能为空', { trigger: 'blur' }),
        maxLengthRule(100, '任务名称不能超过 100 个字符')
      ],
      versionDesc: [requiredRule('请选择版本情况', { trigger: 'change' })],
      // 计划起止日期选填：导入任务模板不含该列，未填时状态按「测试版本时间前即开发中」推算；
      // 结束日期仍需挂先后校验（created 里 push validator），所以保留空规则数组占位
      planStartDate: [],
      planEndDate: [],
      ftDate: [requiredRule('请选择测试版本时间', { trigger: 'change' })],
      releaseDate: [requiredRule('请选择正式版本时间', { trigger: 'change' })],
      prodDate: [requiredRule('请选择投产时间', { trigger: 'change' })]
    };

    return {
      detailWorkloadFields: DETAIL_WORKLOAD_FIELDS,
      versionDescOptions: VERSION_DESC_OPTIONS,
      form: emptyForm(),
      persons: [],
      saving: false,
      rules
    };
  },
  computed: {
    isEdit() {
      return !!(this.task && this.task.taskId);
    },
    /** 版本情况是否为「仅配合测试」：是则可没有负责人与参与人 */
    isJointTest() {
      return this.form.versionDesc === '仅配合测试';
    },
    /** 任务总工作量合计 = 各需求项总工作量之和（只读展示，提交后由后端汇总落库） */
    totalWorkload() {
      return formatOne(this.form.items.reduce((sum, item) => sum + (Number(item.workload) || 0), 0));
    },
    /** 任务开发工作量合计 = 各需求项（功能 + 非功能 + 管控）之和 */
    totalDevWorkload() {
      const sum = this.form.items.reduce((acc, item) => {
        const func = Number(item.funcWorkload) || 0;
        const nonFunc = Number(item.nonFuncWorkload) || 0;
        const control = Number(item.controlWorkload) || 0;
        return acc + func + nonFunc + control;
      }, 0);
      return formatOne(sum);
    }
  },
  created() {
    /*
     * 里程碑先后校验（R-T7 / 假设 A-01：ft <= release <= prod）。
     * 规则对象在 data 里拿不到 this，无法读 form，所以在这里追加。
     * 错误挂在「应该改的那个字段」上：release 与 ft 比、prod 与 release 比。
     * 后端仍会独立校验并返回 2001，前端拦只为省一次必然失败的请求。
     */
    this.rules.releaseDate.push({ validator: this.validateReleaseAfterFt, trigger: 'change' });
    this.rules.prodDate.push({ validator: this.validateProdAfterRelease, trigger: 'change' });
    // 计划开始/结束的先后校验挂到结束日期上
    this.rules.planEndDate.push({ validator: this.validatePlanEndAfterStart, trigger: 'change' });
  },
  watch: {
    visible(val) {
      if (val) {
        this.init();
      }
    }
  },
  methods: {
    init() {
      this.form = this.isEdit ? this.fromTask(this.task) : emptyForm();
      this.loadPersons();
      this.$nextTick(() => {
        if (this.$refs.form) {
          this.$refs.form.clearValidate();
        }
      });
    },
    fromTask(task) {
      const form = emptyForm();
      TEXT_FIELDS.forEach(key => {
        form[key] = task[key] || '';
      });
      form.taskNo = task.taskNo || '';
      form.taskName = task.taskName || '';
      form.planStartDate = task.planStartDate || '';
      form.planEndDate = task.planEndDate || '';
      form.ftDate = task.ftDate || '';
      form.releaseDate = task.releaseDate || '';
      form.prodDate = task.prodDate || '';
      form.description = task.description || '';
      form.members = (task.members || []).map(item => ({ personId: item.personId, isOwner: item.isOwner, devTask: item.devTask || '' }));
      const rows = (task.items || []).map(item => {
        const row = newItemRow();
        row.itemId = item.itemId || '';
        row.itemName = item.itemName || '';
        const workload = Number(item.workload);
        row.workload = Number.isFinite(workload) ? workload : 0;
        OPTIONAL_NUMERIC_FIELDS.forEach(key => {
          row[key] = item[key] === null || item[key] === undefined ? '' : String(item[key]);
        });
        return row;
      });
      form.items = rows.length ? rows : [newItemRow()];
      return form;
    },
    addItem() {
      this.form.items.push(newItemRow());
    },
    removeItem(index) {
      if (this.form.items.length <= 1) {
        return;
      }
      this.form.items.splice(index, 1);
    },
    /**
     * 校验并组装需求项入参：名称必填且不重复；总工作量 0~9999.9、0.5 步进；明细字段与后端同口径。
     * @returns {Object} { items, error }
     */
    collectItems() {
      const errors = [];
      const items = this.form.items.map((row, idx) => {
        const label = '需求项 ' + (idx + 1);
        const name = String(row.itemName || '').trim();
        if (!name) {
          errors.push(label + '：需求项名称不能为空');
        } else if (name.length > 200) {
          errors.push(label + '：需求项名称不能超过 200 个字符');
        }
        const workload = Number(row.workload);
        if (!Number.isFinite(workload) || workload < 0 || workload > 9999.9) {
          errors.push(label + '：总工作量必须在 0 ~ 9999.9 之间');
        } else if (Math.abs(workload * 2 - Math.round(workload * 2)) > 1e-6) {
          errors.push(label + '：总工作量必须是 0.5 的整数倍');
        }
        const built = { itemId: row.itemId || undefined, itemName: name, workload };
        OPTIONAL_NUMERIC_FIELDS.forEach(key => {
          const text = String(row[key] === null || row[key] === undefined ? '' : row[key]).trim();
          if (text === '') {
            built[key] = null;
            return;
          }
          const isPoint = key === 'functionPoint';
          const maxScale = isPoint ? 2 : 1;
          const max = isPoint ? FUNCTION_POINT_MAX : DETAIL_WORKLOAD_MAX;
          const pattern = maxScale === 1 ? /^\d+(\.\d)?$/ : /^\d+(\.\d{1,2})?$/;
          if (!pattern.test(text)) {
            errors.push(label + '：' + numericFieldLabel(key) + '须为非负数，最多 ' + maxScale + ' 位小数');
          } else if (Number(text) > max) {
            errors.push(label + '：' + numericFieldLabel(key) + '不能超过 ' + max);
          } else {
            built[key] = Number(text);
          }
        });
        return built;
      });
      const names = items.map(item => item.itemName).filter(Boolean);
      if (new Set(names).size !== names.length) {
        errors.push('同一任务下需求项名称不能重复');
      }
      return { items, error: errors.length ? errors[0] : '' };
    },
    loadPersons() {
      listPerson({ status: 1, pageSize: 100 }).then(res => {
        const active = res.code === CODE_SUCCESS ? (res.data.list || []) : [];
        this.persons = this.mergeDeparted(active);
      });
    },
    /**
     * 在岗人员 + 本任务里已存在但已离场的人。
     * 离场人员不允许新增，但编辑历史任务时必须能在列表里显示出来，否则一保存就被剔除。
     */
    mergeDeparted(active) {
      const persons = active.map(item => ({
        personId: item.personId,
        personName: item.personName,
        status: item.status
      }));
      if (!this.isEdit) {
        return persons;
      }
      const activeIds = persons.map(item => item.personId);
      (this.task.members || []).forEach(item => {
        if (activeIds.indexOf(item.personId) === -1) {
          persons.push({ personId: item.personId, personName: item.personName, status: 2 });
        }
      });
      return persons;
    },
    /**
     * 正式版本时间不得早于测试版本时间（R-T7 / A-01）
     * @param {Object} rule 规则对象
     * @param {String} value 当前字段值
     * @param {Function} callback 校验回调
     */
    validateReleaseAfterFt(rule, value, callback) {
      if (value && this.form.ftDate && value < this.form.ftDate) {
        callback(new Error('正式版本时间不能早于测试版本时间'));
        return;
      }
      callback();
    },
    /**
     * 投产时间不得早于正式版本时间（R-T7 / A-01）
     * @param {Object} rule 规则对象
     * @param {String} value 当前字段值
     * @param {Function} callback 校验回调
     */
    validateProdAfterRelease(rule, value, callback) {
      if (value && this.form.releaseDate && value < this.form.releaseDate) {
        callback(new Error('投产时间不能早于正式版本时间'));
        return;
      }
      callback();
    },
    /**
     * 计划结束日期不得早于计划开始日期
     * @param {Object} rule 规则对象
     * @param {String} value 当前字段值
     * @param {Function} callback 校验回调
     */
    validatePlanEndAfterStart(rule, value, callback) {
      if (value && this.form.planStartDate && value < this.form.planStartDate) {
        callback(new Error('计划结束日期不能早于计划开始日期'));
        return;
      }
      callback();
    },
    handleSubmit() {
      this.$refs.form.validate(valid => {
        if (!valid) {
          return;
        }
        // 「仅配合测试」任务可不指定负责人与参与人；「有版本」任务新建/编辑都必须至少有一名参与人
        if (!this.isJointTest && !this.form.members.length) {
          this.$message.error('版本情况为「有版本」时请至少选择 1 名参与人');
          return;
        }
        const collected = this.collectItems();
        if (collected.error) {
          this.$message.error(collected.error);
          return;
        }
        const payload = Object.assign({}, this.form);
        payload.taskNo = (payload.taskNo || '').trim();
        payload.taskName = (payload.taskName || '').trim();
        TEXT_FIELDS.forEach(key => {
          payload[key] = String(payload[key] === null || payload[key] === undefined ? '' : payload[key]).trim();
        });
        // 任务级工作量由服务端按需求项汇总，提交时只传 items（不传顶层 workload/func 等字段）
        payload.items = collected.items;
        if (this.isEdit) {
          // 任务状态由系统维护，表单不提交 status（任务单状态走 taskSheetStatus 字段）
          payload.taskId = this.task.taskId;
          payload.version = this.task.version;
        }
        this.saving = true;
        const request = this.isEdit ? updateTask(payload) : createTask(payload);
        request
          .then(res => {
            if (res.code === CODE_SUCCESS) {
              this.$message.success(this.isEdit ? '已保存' : '已创建');
              this.$emit('saved');
            } else {
              this.$message.error(res.msg || '保存失败');
            }
          })
          .catch(() => {})
          .then(() => {
            this.saving = false;
          });
      });
    },
    handleClose() {
      this.$emit('close');
    }
  }
};
</script>

<style>
/* 弹窗结构与内部控件覆盖：custom-class 挂在 el-dialog 内部节点，拿不到 scoped 属性，故用全局前缀 */
.task-form-dialog {
  max-width: calc(100vw - 32px);
  border-radius: var(--radius-lg);
}

.task-form-dialog .el-dialog__header {
  padding: var(--space-4) var(--space-5);
  border-bottom: 1px solid var(--color-neutral-200);
}

.task-form-dialog .el-dialog__headerbtn {
  top: var(--space-4);
  right: var(--space-4);
}

.task-form-dialog .el-dialog__body {
  max-height: 64vh;
  overflow-y: auto;
  padding: var(--space-4) var(--space-5);
  background-color: var(--color-neutral-50);
}

.task-form-dialog .el-dialog__footer {
  padding: var(--space-3) var(--space-5);
  border-top: 1px solid var(--color-neutral-200);
}

/* 顶部标签 + 紧凑网格：长表单按卡片分区，减少左侧长标签造成的错位与留白 */
.task-form-dialog .task-form .el-form-item {
  margin-bottom: 0;
}

.task-form-dialog .task-form .el-form-item__label {
  padding: 0 0 var(--space-1);
  font-size: var(--text-sm);
  line-height: var(--lh-sm);
  color: var(--color-neutral-700);
  font-weight: 500;
}

.task-form-dialog .task-form .el-form-item__content {
  line-height: normal;
}

.task-form-dialog .task-form .el-form-item__error {
  position: static;
  padding-top: var(--space-1);
}

.task-form-dialog .task-form .el-input-number {
  width: 100%;
}
</style>

<style scoped>
/* ---------- 弹窗标题 ---------- */
.dialog-title {
  display: flex;
  align-items: center;
  gap: var(--space-3);
}

.dialog-title-icon {
  display: inline-flex;
  flex: 0 0 auto;
  align-items: center;
  justify-content: center;
  width: 32px;
  height: 32px;
  color: var(--color-primary-600);
  background-color: var(--color-primary-50);
  border: 1px solid var(--color-primary-200);
  border-radius: var(--radius-md);
}

.dialog-title-text {
  display: flex;
  flex-direction: column;
  min-width: 0;
}

.dialog-title-main {
  font-size: var(--text-h4);
  line-height: var(--lh-h4);
  font-weight: 600;
  color: var(--color-neutral-900);
}

.dialog-title-sub {
  margin-top: var(--space-1);
  font-size: var(--text-caption);
  line-height: var(--lh-caption);
  color: var(--color-neutral-500);
}

/* ---------- 分区卡片 ---------- */
.form-card {
  padding: var(--space-4) var(--space-5);
  background-color: var(--color-neutral-0);
  border: 1px solid var(--color-neutral-200);
  border-radius: var(--radius-lg);
  box-shadow: var(--shadow-sm);
}

.form-card + .form-card {
  margin-top: var(--space-3);
}

.card-head {
  display: flex;
  align-items: center;
  gap: var(--space-2);
  margin-bottom: var(--space-3);
  padding-bottom: var(--space-2);
  border-bottom: 1px solid var(--color-neutral-100);
}

.card-icon {
  display: inline-flex;
  flex: 0 0 auto;
  align-items: center;
  justify-content: center;
  width: 26px;
  height: 26px;
  color: var(--color-primary-600);
  background-color: var(--color-primary-50);
  border-radius: var(--radius-sm);
}

.card-head-text {
  display: flex;
  flex-wrap: wrap;
  align-items: baseline;
  gap: var(--space-2);
  min-width: 0;
}

.card-title {
  font-size: var(--text-body);
  line-height: var(--lh-body);
  font-weight: 600;
  color: var(--color-neutral-900);
}

.card-desc {
  font-size: var(--text-caption);
  line-height: var(--lh-caption);
  color: var(--color-neutral-500);
}

/* ---------- 字段网格 ---------- */
.field-grid {
  display: grid;
  grid-template-columns: minmax(0, 1fr);
  gap: var(--space-3) var(--space-4);
}

.field-grid.cols-2 {
  grid-template-columns: repeat(2, minmax(0, 1fr));
}

.field-grid.cols-3 {
  grid-template-columns: repeat(3, minmax(0, 1fr));
}

.field-grid.cols-5 {
  grid-template-columns: repeat(5, minmax(0, 1fr));
  gap: var(--space-3);
}

.field-full {
  grid-column: 1 / -1;
}

.inline-control {
  display: flex;
  align-items: center;
  gap: var(--space-2);
}

.inline-control .unit {
  flex: 0 0 auto;
  font-size: var(--text-caption);
  line-height: var(--lh-caption);
  color: var(--color-neutral-500);
}

.item-add-btn {
  flex: 0 0 auto;
  margin-left: auto;
}

.item-card {
  padding: var(--space-3) var(--space-4);
  background-color: var(--color-neutral-50);
  border: 1px solid var(--color-neutral-200);
  border-radius: var(--radius-md);
}

.item-card + .item-card {
  margin-top: var(--space-3);
}

.item-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: var(--space-2);
}

.item-index {
  font-size: var(--text-sm);
  line-height: var(--lh-sm);
  font-weight: 600;
  color: var(--color-neutral-800);
}

.item-remove {
  padding: 0;
  font-size: var(--text-caption);
  color: var(--color-danger-600, var(--color-primary-600));
}

.item-total {
  display: flex;
  flex-wrap: wrap;
  gap: var(--space-5);
  margin-top: var(--space-3);
  padding: var(--space-2) var(--space-3);
  font-size: var(--text-sm);
  line-height: var(--lh-sm);
  color: var(--color-neutral-700);
  background-color: var(--color-primary-50);
  border: 1px solid var(--color-primary-200);
  border-radius: var(--radius-sm);
}

.item-total strong {
  font-weight: 600;
  color: var(--color-primary-600);
}

.sub-title {
  margin: var(--space-4) 0 var(--space-2);
  font-size: var(--text-caption);
  line-height: var(--lh-caption);
  font-weight: 600;
  color: var(--color-neutral-600);
}

.hint,
.card-hint {
  font-size: var(--text-caption);
  line-height: var(--lh-caption);
  color: var(--color-neutral-500);
}

.hint {
  margin-top: var(--space-1);
}

.card-hint {
  margin: var(--space-3) 0 0;
}
</style>
