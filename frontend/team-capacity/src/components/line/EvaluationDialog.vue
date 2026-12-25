<template>
  <el-dialog
    title="新增主观评价"
    :visible.sync="dialogVisible"
    width="520px"
    :close-on-click-modal="false"
    @close="clear"
  >
    <el-form :model="form" label-width="96px" size="small">
      <el-form-item label="被评人">
        <el-select
          v-model="form.evaluateePersonId"
          placeholder="选择参评成员"
          filterable
          :disabled="!!presetPerson"
          style="width: 100%"
        >
          <el-option
            v-for="person in candidates"
            :key="person.personId"
            :label="person.personName"
            :value="person.personId"
          />
        </el-select>
        <p class="form-hint">{{ presetPerson ? '当前成员已锁定；不能评价本人。' : '可评价全部参评成员（含条线负责人）；不能评价本人。' }}</p>
      </el-form-item>
      <el-form-item label="分数">
        <el-input v-model="form.score" placeholder="0.00–100.00，最多 2 位小数" />
        <p class="form-hint">按评价时间归属到月/季/年；同一周期内最新一条为该成员当前主观分，历史评价保留。</p>
      </el-form-item>
      <el-form-item label="备注">
        <el-input v-model="form.remark" type="textarea" :rows="3" maxlength="200" placeholder="选填，≤200 字" />
      </el-form-item>
    </el-form>
    <div slot="footer">
      <el-button size="small" @click="dialogVisible = false">取消</el-button>
      <el-button size="small" type="primary" :loading="saving" @click="submit">确定提交</el-button>
    </div>
  </el-dialog>
</template>

<script>
import { CODE_SUCCESS } from '@/constants';
import { createEvaluation } from '@/api/lineApi';

/**
 * 主观评价弹窗（团队负责人/系统管理员）：支持从成员行传入被评人并锁定；提交期间禁用按钮，失败保留已填内容。
 */
export default {
  name: 'EvaluationDialog',
  props: {
    visible: { type: Boolean, default: false },
    participants: { type: Array, default: () => [] },
    presetPerson: { type: Object, default: null }
  },
  data() {
    return {
      saving: false,
      form: { evaluateePersonId: '', score: '', remark: '' },
      requestId: ''
    };
  },
  computed: {
    dialogVisible: {
      get() {
        return this.visible;
      },
      set(value) {
        this.$emit('update:visible', value);
      }
    },
    candidates() {
      const myId = this.$store.getters.userInfo ? this.$store.getters.userInfo.personId : null;
      return this.participants.filter(person => person.personId !== myId);
    }
  },
  methods: {
    /** 父组件打开弹窗后调用：重置表单并生成幂等请求号；可传入被评成员锁定 */
    prepare(preset) {
      this.form = { evaluateePersonId: preset && preset.personId ? preset.personId : '', score: '', remark: '' };
      this.requestId = this.uuid();
    },
    clear() {
      this.form = { evaluateePersonId: '', score: '', remark: '' };
      this.requestId = '';
    },
    uuid() {
      return 'xxxxxxxx-xxxx-4xxx-yxxx-xxxxxxxxxxxx'.replace(/[xy]/g, ch => {
        const r = Math.floor(Math.random() * 16);
        const v = ch === 'x' ? r : ((r & 0x3) | 0x8);
        return v.toString(16);
      });
    },
    submit() {
      if (!this.form.evaluateePersonId) {
        this.$message.warning('请选择被评人');
        return;
      }
      const score = String(this.form.score || '').trim();
      if (!/^\d{1,3}(\.\d{1,2})?$/.test(score) || Number(score) < 0 || Number(score) > 100) {
        this.$message.warning('分数须为 0.00–100.00，最多 2 位小数');
        return;
      }
      const remark = (this.form.remark || '').trim();
      if (remark.length > 200) {
        this.$message.warning('备注不能超过 200 个字符');
        return;
      }
      this.saving = true;
      createEvaluation({
        evaluateePersonId: this.form.evaluateePersonId,
        score,
        remark,
        requestId: this.requestId
      })
        .then(res => {
          if (res.code === CODE_SUCCESS) {
            this.$message.success('评价已提交');
            this.dialogVisible = false;
            this.$emit('success', res.data);
          } else {
            this.$message.error(res.msg || '提交失败');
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
.form-hint {
  margin: var(--space-1) 0 0;
  font-size: var(--text-caption);
  line-height: var(--lh-caption);
  color: var(--color-neutral-500);
}
</style>
