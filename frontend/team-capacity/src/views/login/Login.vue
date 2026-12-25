<template>
  <div class="login-page">
    <div class="login-card">
      <h1 class="login-title">团队开发任务与产能管理系统</h1>

      <el-form ref="loginForm" :model="form" :rules="rules" label-position="top" @submit.native.prevent>
        <el-form-item label="账号" prop="username">
          <el-input
            v-model="form.username"
            maxlength="32"
            placeholder="请输入登录账号"
            autocomplete="username"
            @keyup.enter.native="handleLogin"
          />
        </el-form-item>

        <el-form-item label="密码" prop="password">
          <el-input
            v-model="form.password"
            type="password"
            maxlength="32"
            placeholder="请输入密码"
            show-password
            autocomplete="current-password"
            @keyup.enter.native="handleLogin"
          />
        </el-form-item>
      </el-form>

      <div class="login-submit">
        <el-button type="primary" :loading="submitting" class="login-submit-btn" @click="handleLogin">
          登录
        </el-button>
      </div>

      <div class="login-footer text-muted">
        账号由管理员创建并分配角色；忘记密码请联系管理员重置
      </div>
    </div>
  </div>
</template>

<script>
import { CODE_SUCCESS } from '@/constants';
import { menuTree } from '@/router';
import { firstAccessiblePath } from '@/router/menu';

export default {
  name: 'Login',
  data() {
    return {
      form: {
        username: '',
        password: ''
      },
      submitting: false,
      rules: {
        username: [{ required: true, message: '请输入登录账号', trigger: 'blur' }],
        password: [{ required: true, message: '请输入密码', trigger: 'blur' }]
      }
    };
  },
  methods: {
    handleLogin() {
      this.$refs.loginForm.validate(valid => {
        if (!valid) {
          return;
        }
        this.submitting = true;
        this.$store
          .dispatch('login', {
            username: (this.form.username || '').trim(),
            password: this.form.password
          })
          .then(res => {
            if (res.code === CODE_SUCCESS) {
              // 首次登录 / 密码被重置：先改密（服务端也有强制改密拦截兜底）
              if (res.data.mustChangePwd) {
                this.$router.replace('/change-password');
                return;
              }
              // 落地页按权限从菜单算，不写死 /person
              const redirect = this.$route.query.redirect
                || firstAccessiblePath(menuTree, this.$store.getters.permissions);
              this.$router.replace(redirect);
            } else {
              this.$message.error(res.msg || '登录失败');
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
/* 登录页：中性底 + 主色极浅氛围，避免大面积品牌红（ui.md §2.6 配比 60-30-10） */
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

/* 登录页主标题：h2 档（ui.md §3.2） */
.login-title {
  margin: 0 0 var(--space-6);
  font-size: var(--text-h2);
  line-height: var(--lh-h2);
  font-weight: 600;
  text-align: center;
  color: var(--color-neutral-900);
}

/* 提交按钮：独立于表单，撑满卡片内容宽，左右留白对称 */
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
