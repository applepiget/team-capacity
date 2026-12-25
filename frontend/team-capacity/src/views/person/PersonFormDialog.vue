<template>
  <el-dialog
    :title="isEdit ? '编辑人员' : '新增人员'"
    :visible="visible"
    width="480px"
    :close-on-click-modal="false"
    @close="handleClose"
  >
    <el-form ref="personForm" :model="form" :rules="rules" label-width="90px">
      <el-form-item label="姓名" prop="personName">
        <el-input v-model="form.personName" maxlength="50" show-word-limit placeholder="请输入姓名" />
      </el-form-item>
      <el-form-item label="类型" prop="personType">
        <el-radio-group v-model="form.personType">
          <el-radio v-for="item in personTypeOptions" :key="item.value" :label="item.value">
            {{ item.label }}
          </el-radio>
        </el-radio-group>
      </el-form-item>
      <el-form-item label="状态" prop="status">
        <el-radio-group v-model="form.status">
          <el-radio v-for="item in personStatusOptions" :key="item.value" :label="item.value">
            {{ item.label }}
          </el-radio>
        </el-radio-group>
      </el-form-item>
      <el-form-item label="计产能" prop="capacityFlag">
        <el-switch v-model="form.capacityFlag" :active-value="1" :inactive-value="0" />
        <span class="text-muted form-hint">关闭后该人员不计入产能，但仍保留任务关联</span>
      </el-form-item>
      <el-form-item label="备注" prop="remark">
        <el-input
          v-model="form.remark"
          type="textarea"
          :rows="3"
          maxlength="200"
          show-word-limit
          placeholder="选填，200 字以内"
        />
      </el-form-item>
    </el-form>

    <div slot="footer">
      <el-button @click="handleClose">取消</el-button>
      <el-button type="primary" :loading="submitting" @click="handleSubmit">保存</el-button>
    </div>
  </el-dialog>
</template>

<script>
import { createPerson, updatePerson } from '@/api/personApi';
import { CODE_SUCCESS, PERSON_STATUS_OPTIONS, PERSON_STATUS_ON_DUTY, PERSON_TYPE_OPTIONS, PERSON_TYPE_SELF } from '@/constants';
import { requiredRule, maxLengthRule } from '@/utils/formValidators';

export default {
  name: 'PersonFormDialog',
  props: {
    visible: {
      type: Boolean,
      default: false
    },
    // 传入既有行即为编辑；为 null 表示新增
    person: {
      type: Object,
      default: null
    }
  },
  data() {
    return {
      personTypeOptions: PERSON_TYPE_OPTIONS,
      personStatusOptions: PERSON_STATUS_OPTIONS,
      submitting: false,
      form: this.buildForm(null),
      rules: {
        personName: [
          requiredRule('请输入姓名', { trigger: 'blur' }),
          maxLengthRule(50, '姓名不能超过 50 个字符')
        ],
        personType: [requiredRule('请选择类型', { trigger: 'change' })],
        status: [requiredRule('请选择状态', { trigger: 'change' })],
        remark: [maxLengthRule(200, '备注不能超过 200 个字符')]
      }
    };
  },
  computed: {
    isEdit() {
      return !!this.form.personId;
    }
  },
  watch: {
    // 弹窗每次打开都按入参重建表单，避免残留上一次的编辑内容
    visible(val) {
      if (val) {
        this.form = this.buildForm(this.person);
        this.$nextTick(() => {
          this.$refs.personForm.clearValidate();
        });
      }
    }
  },
  methods: {
    /**
     * 按行数据构建表单模型
     * @param {Object|null} person 人员行
     * @returns {Object} 表单模型
     */
    buildForm(person) {
      if (!person) {
        return {
          personId: '',
          personName: '',
          personType: PERSON_TYPE_SELF,
          status: PERSON_STATUS_ON_DUTY,
          capacityFlag: 1,
          remark: ''
        };
      }
      return {
        personId: person.personId,
        personName: person.personName,
        personType: person.personType,
        status: person.status,
        capacityFlag: person.capacityFlag,
        remark: person.remark || ''
      };
    },

    handleSubmit() {
      this.$refs.personForm.validate(valid => {
        if (!valid) {
          // 校验不通过不发请求
          return;
        }
        this.submitting = true;
        const payload = {
          personName: this.form.personName.trim(),
          personType: this.form.personType,
          status: this.form.status,
          capacityFlag: this.form.capacityFlag,
          remark: this.form.remark
        };
        const request = this.isEdit
          ? updatePerson(Object.assign({ personId: this.form.personId }, payload))
          : createPerson(payload);

        request
          .then(res => {
            if (res.code === CODE_SUCCESS) {
              this.$message.success(this.isEdit ? '保存成功' : '新增成功');
              this.$emit('saved');
            } else {
              this.$message.error(res.msg || '保存失败');
            }
          })
          .catch(() => {})
          .then(() => {
            this.submitting = false;
          });
      });
    },

    handleClose() {
      this.$emit('close');
    }
  }
};
</script>

<style scoped>
.form-hint {
  margin-left: var(--space-3);
  font-size: var(--text-caption);
}
</style>
