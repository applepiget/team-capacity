<template>
  <el-dialog
    title="调整工作量"
    :visible="visible"
    width="600px"
    :close-on-click-modal="false"
    @close="handleClose"
  >
    <p class="workload-tip">{{ task ? task.taskName : '—' }}</p>
    <el-table :data="rows" border size="small" empty-text="暂无可调整的需求项">
      <el-table-column type="index" label="序号" width="60" />
      <el-table-column prop="itemName" label="需求项名称" min-width="200" show-overflow-tooltip />
      <el-table-column label="总工作量（人天）" width="180">
        <template slot-scope="scope">
          <el-input-number
            v-model="scope.row.workload"
            size="mini"
            :min="0"
            :max="9999.9"
            :step="0.5"
            :precision="1"
            controls-position="right"
          />
        </template>
      </el-table-column>
    </el-table>
    <p class="workload-total">
      任务总工作量合计：<strong>{{ totalWorkload }}</strong> 人天（按需求项自动合计）
    </p>
    <p class="workload-hint">
      按需求项调整总工作量（功能/非功能/管控工作量不变）；任务名称、日期与参与人由系统管理员维护。
    </p>

    <span slot="footer">
      <el-button size="small" @click="handleClose">取消</el-button>
      <el-button size="small" type="primary" :loading="saving" :disabled="!rows.length" @click="handleSubmit">保存</el-button>
    </span>
  </el-dialog>
</template>

<script>
import { updateTaskWorkload } from '@/api/taskApi';
import { CODE_SUCCESS } from '@/constants';

/** 保留 1 位小数的展示文本 */
function formatOne(value) {
  return (Math.round((Number(value) || 0) * 10) / 10).toFixed(1);
}

export default {
  name: 'WorkloadDialog',
  props: {
    visible: {
      type: Boolean,
      default: false
    },
    // 详情 VO，需要 taskId / taskName / version / items（含每个需求项的 itemId、itemName、workload）
    //
    // 注意：这里的 default 只在父组件「不传」时才生效。父组件写 :task="null" 是显式传值，
    // default 会被绕过、prop 仍然是 null。所以模板侧必须自己判空（见 task ? task.taskName），
    // 单靠 default 兜不住——el-dialog 在 visible=false 时内容照样渲染，一刷新就炸。
    task: {
      type: Object,
      default: () => ({})
    }
  },
  data() {
    return {
      // 每行：{ itemId, itemName, workload, original }
      rows: [],
      saving: false
    };
  },
  computed: {
    totalWorkload() {
      return formatOne(this.rows.reduce((sum, row) => sum + (Number(row.workload) || 0), 0));
    }
  },
  watch: {
    visible(val) {
      if (val) {
        // 每次都从当前任务重新取值：列表里改了别的任务后复用同一个弹窗实例，
        // 不复位就会带着上一条任务的数据进来。
        const items = (this.task && this.task.items) || [];
        this.rows = items.map(item => {
          const current = Number(item.workload);
          const workload = Number.isFinite(current) ? current : 0;
          return {
            itemId: item.itemId,
            itemName: item.itemName || '—',
            workload,
            original: workload
          };
        });
      }
    }
  },
  methods: {
    handleSubmit() {
      if (!this.task || !this.task.taskId) {
        this.$message.error('任务信息缺失，请刷新后重试');
        return;
      }
      const changed = [];
      let error = '';
      this.rows.forEach((row, idx) => {
        const label = '需求项 ' + (idx + 1);
        const value = Number(row.workload);
        if (!Number.isFinite(value) || value < 0 || value > 9999.9) {
          error = error || (label + '：总工作量必须在 0 ~ 9999.9 之间');
          return;
        }
        if (Math.abs(value * 2 - Math.round(value * 2)) > 1e-6) {
          error = error || (label + '：总工作量必须是 0.5 的整数倍');
          return;
        }
        if (value !== row.original) {
          changed.push({ itemId: row.itemId, workload: value });
        }
      });
      if (error) {
        this.$message.error(error);
        return;
      }
      if (!changed.length) {
        this.$message.info('工作量未变化');
        this.handleClose();
        return;
      }
      this.saving = true;
      updateTaskWorkload({
        taskId: this.task.taskId,
        items: changed,
        version: this.task.version
      })
        .then(res => {
          if (res.code === CODE_SUCCESS) {
            this.$message.success('工作量已更新');
            this.$emit('saved');
          } else {
            // 2006 版本冲突、2001 步进不合法都靠 msg 透出，不在这里猜
            this.$message.error(res.msg || '保存失败');
          }
        })
        .catch(() => {})
        .then(() => {
          this.saving = false;
        });
    },
    handleClose() {
      this.$emit('close');
    }
  }
};
</script>

<style scoped>
.workload-tip {
  margin: 0 0 var(--space-3);
  font-size: var(--text-body);
  font-weight: 600;
  color: var(--color-neutral-800);
}

.workload-total {
  margin: var(--space-3) 0 0;
  font-size: var(--text-sm);
  line-height: var(--lh-sm);
  color: var(--color-neutral-700);
}

.workload-total strong {
  font-weight: 600;
  color: var(--color-primary-600);
}

.workload-hint {
  margin: var(--space-2) 0 0;
  font-size: var(--text-caption);
  line-height: 1.6;
  color: var(--color-neutral-500);
}
</style>
