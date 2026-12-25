<template>
  <el-dialog
    :title="title"
    :visible="visible"
    width="640px"
    :close-on-click-modal="false"
    @close="handleClose"
  >
    <p class="batch-hint">
      已选 {{ count }} 项；仅勾选的字段会被修改，未勾选的字段保持原值。文本留空表示清空该字段。
    </p>
    <el-form label-width="110px" size="small">
      <el-form-item v-for="field in fields" :key="field.key" :label="field.label">
        <div class="field-row">
          <el-checkbox
            v-model="form[field.key].checked"
            :aria-label="'修改' + field.label"
          />
          <el-select
            v-if="field.type === 'select'"
            v-model="form[field.key].value"
            :disabled="!form[field.key].checked"
            :placeholder="'请选择' + field.label"
            class="field-control"
          >
            <el-option
              v-for="item in field.options"
              :key="item.value"
              :label="item.label"
              :value="item.value"
            />
          </el-select>
          <el-input
            v-else
            v-model="form[field.key].value"
            :disabled="!form[field.key].checked"
            :maxlength="field.maxlength"
            :placeholder="field.placeholder || '输入新的内容'"
            class="field-control"
          />
        </div>
      </el-form-item>
    </el-form>

    <span slot="footer">
      <el-button size="small" @click="handleClose">取消</el-button>
      <el-button size="small" type="primary" :loading="saving" @click="handleSubmit">保存</el-button>
    </span>
  </el-dialog>
</template>

<script>
/**
 * 通用批量编辑弹窗：由字段配置驱动（人员 / 任务共用）。
 *
 * <p>「勾选才修改」是这里的核心语义：批量接口只改传入字段，不传即保持原值。
 * 若所有控件默认生效，用户只想改「优先级」时会把其它空值一路写进库里清空别人字段。
 * 所以每一项都带勾选框，提交时只收集勾选项；一个都没勾就拦住并提示。</p>
 */
export default {
  name: 'BatchEditDialog',
  props: {
    visible: {
      type: Boolean,
      default: false
    },
    title: {
      type: String,
      default: '批量编辑'
    },
    // 已选条数，仅用于文案提示
    count: {
      type: Number,
      default: 0
    },
    /**
     * 字段配置：[{ key, label, type: 'select'|'text', options?, maxlength?, placeholder? }]
     */
    fields: {
      type: Array,
      default: () => []
    },
    saving: {
      type: Boolean,
      default: false
    }
  },
  data() {
    // 必须在 data 阶段就按 fields 生成完整结构：visible 变 true 时 render 早于
    // watch 回调执行，若 form 仍是空对象，模板读 form[field.key].checked 会报 undefined
    return {
      form: this.buildForm(this.fields)
    };
  },
  watch: {
    visible: {
      immediate: true,
      handler(val) {
        if (val) {
          this.reset();
        }
      }
    },
    // 字段配置变化（如父组件切换人员/任务字段）时重建，避免读到旧结构
    fields() {
      this.reset();
    }
  },
  methods: {
    buildForm(fields) {
      const form = {};
      (fields || []).forEach(field => {
        form[field.key] = {
          checked: false,
          value: field.type === 'select' ? null : ''
        };
      });
      return form;
    },
    reset() {
      this.form = this.buildForm(this.fields);
    },
    handleSubmit() {
      const payload = {};
      let checkedCount = 0;
      for (let i = 0; i < this.fields.length; i++) {
        const field = this.fields[i];
        const item = this.form[field.key];
        if (!item || !item.checked) {
          continue;
        }
        if (field.type === 'select') {
          if (item.value === null || item.value === undefined || item.value === '') {
            this.$message.error('请选择「' + field.label + '」的修改值');
            return;
          }
          payload[field.key] = item.value;
        } else {
          // 文本原样 trim 后提交：空串表示清空该字段（后端 trimToNull 落库）
          payload[field.key] = String(item.value === null || item.value === undefined ? '' : item.value).trim();
        }
        checkedCount++;
      }
      if (checkedCount === 0) {
        this.$message.error('请至少勾选一个要修改的字段');
        return;
      }
      this.$emit('submit', payload);
    },
    handleClose() {
      this.$emit('close');
    }
  }
};
</script>

<style scoped>
.batch-hint {
  margin: 0 0 var(--space-4);
  font-size: var(--text-sm);
  line-height: var(--lh-sm);
  color: var(--color-neutral-500);
}

.field-row {
  display: flex;
  align-items: center;
  gap: var(--space-3);
}

.field-control {
  width: 280px;
}
</style>
