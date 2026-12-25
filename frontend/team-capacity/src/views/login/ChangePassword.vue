<template>
  <div class="login-page">
    <div class="login-card">
      <h1 class="login-title">修改密码</h1>

      <p v-if="forced" class="change-tip">首次登录或密码已被重置，请先修改密码后再使用系统</p>

      <el-form ref="pwdForm" :model="form" :rules="rules" label-position="top" @submit.native.prevent>
        <el-form-item label="当前密码" prop="oldPassword">
          <el-input v-model="form.oldPassword" type="password" maxlength="32" show-password placeholder="请输入当前密码" />
        </el-form-item>
        <el-form-item label="新密码" prop="newPassword">
          <el-input v-model="form.newPassword" type="password" maxlength="32" show-password placeholder="请输入新密码" />
        </el-form-item>
        <el-form-item label="确认新密码" prop="confirmPassword">
          <el-input v-model="form.confirmPassword" type="password" maxlength="32" show-password placeholder="请再次输入新密码" />
        </el-form-item>
      </el-form>

      <p class="pwd-hint">8 ~ 32 位，须同时包含大写字母、小写字母、数字和特殊字符，仅支持 ASCII 可见字符，不能与账号名相同</p>

      <div class="login-submit">
        <el-button type="primary" :loading="submitting" class="login-submit-btn" @click="handleSubmit">
          确认修改
        </el-button>
      </div>

      <div class="login-footer text-muted">修改成功后需使用新密码重新登录</div>
    </div>
  </div>
</template>

<script>
import { CODE_SUCCESS } from '@/constants';

/**
 * 新密码策略校验（与后端 PasswordHasher.validate 同口径）：8~32 位、ASCII 可见字符、
 * 必含大写字母、小写字母、数字和特殊字符
 * @param {String} value 新密码
 * @returns {String|null} 错误信息；通过返回 null
 */
function validatePolicy(value) {
  if (!value || value.length < 8 || value.length > 32) {
    return '密码长度须为 8 ~ 32 位';
  }
  if (!/^[\x21-\x7E]+$/.test(value)) {
    return '密码只能包含字母、数字和常见英文符号，不能包含空格或中文';
  }
  const missing = [];
  if (!/[A-Z]/.test(value)) missing.push('大写字母');
  if (!/[a-z]/.test(value)) missing.push('小写字母');
  if (!/[0-9]/.test(value)) missing.push('数字');
  if (!/[^A-Za-z0-9]/.test(value)) missing.push('特殊字符');
  if (missing.length > 0) {
    return '强口令须同时包含大写字母、小写字母、数字和特殊字符，缺少：' + missing.join('、');
  }
  return null;
}

export default {
  name: 'ChangePassword',
  data() {
    const validateNew = (rule, value, callback) => {
      const error = validatePolicy(value);
      if (error) {
        callback(new Error(error));
        return;
      }
      const username = (this.$store.getters.userInfo && this.$store.getters.userInfo.username) || '';
      if (username && String(value).toLowerCase() === username.toLowerCase()) {
        callback(new Error('密码不能与账号名相同'));
        return;
      }
      if (this.form.oldPassword && value === this.form.oldPassword) {
        callback(new Error('新密码不能与原密码相同'));
        return;
      }
      callback();
    };
    const validateConfirm = (rule, value, callback) => {
      if (!value) {
        callback(new Error('请再次输入新密码'));
        return;
      }
      if (value !== this.form.newPassword) {
        callback(new Error('两次输入的新密码不一致'));
        return;
      }
      callback();
    };
    return {
      form: {
        oldPassword: '',
        newPassword: '',
        confirmPassword: ''
      },
      submitting: false,
      rules: {
        oldPassword: [{ required: true, message: '请输入当前密码', trigger: 'blur' }],
        newPassword: [{ validator: validateNew, trigger: 'blur' }],
        confirmPassword: [{ validator: validateConfirm, trigger: 'blur' }]
      }
    };
  },
  computed: {
    forced() {
      const user = this.$store.getters.userInfo || {};
      return !!user.mustChangePwd;
    }
  },
  methods: {
    handleSubmit() {
      this.$refs.pwdForm.validate(valid => {
        if (!valid) {
          return;
        }
        this.submitting = true;
        this.$store
          .dispatch('changePassword', {
            oldPassword: this.form.oldPassword,
            newPassword: this.form.newPassword
          })
          .then(res => {
            if (res.code === CODE_SUCCESS) {
              this.$message.success('密码已修改，请使用新密码重新登录');
              this.$router.replace('/login');
            } else {
              this.$message.error(res.msg || '修改失败');
            }
          })
          .catch(() => {})
          .then(() => {
            this.submitting = false;
          });
      });
    }
  }
};
</script>

<style scoped>
.login-page {
  display: flex;
  align-items: center;
  justify-content: center;
  height: 100%;
  background: linear-gradient(135deg, var(--color-neutral-50) 0%, var(--color-primary-50) 100%);
}

.login-card {
  width: 460px;
  padding: var(--space-8) var(--space-8) var(--space-5);
  background-color: var(--color-neutral-0);
  border: 1px solid var(--color-neutral-200);
  border-radius: var(--radius-lg);
  box-shadow: var(--shadow-lg);
}

.login-title {
  margin: 0 0 var(--space-4);
  font-size: var(--text-h2);
  line-height: var(--lh-h2);
  font-weight: 600;
  text-align: center;
  color: var(--color-neutral-900);
}

.change-tip {
  margin: 0 0 var(--space-4);
  padding: var(--space-2) var(--space-3);
  font-size: var(--text-sm);
  line-height: var(--lh-sm);
  color: var(--color-warning);
  background-color: var(--color-warning-bg);
  border: 1px solid var(--color-warning-border);
  border-radius: var(--radius-md);
}

.pwd-hint {
  margin: 0 0 var(--space-3);
  font-size: var(--text-caption);
  line-height: var(--lh-caption);
  color: var(--color-neutral-500);
}

.login-submit {
  margin-bottom: var(--space-1);
}

.login-submit-btn {
  width: 100%;
}

.login-footer {
  font-size: var(--text-caption);
  line-height: var(--lh-caption);
  text-align: center;
}
</style>
