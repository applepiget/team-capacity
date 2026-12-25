<template>
  <div class="layout">
    <header class="layout-header">
      <div class="layout-brand">团队开发任务与产能管理系统</div>
      <div class="layout-user">
        <!--
          v-if 不能省：系统管理员/只读用户没有 personName，userLabel 返回空串，
          空 span 仍会占一个 gap，角色标签左边就多出一段莫名留白。
        -->
        <span v-if="userLabel" class="layout-name">{{ userLabel }}</span>
        <span class="layout-role">{{ roleLabel }}</span>
        <span class="layout-divider" aria-hidden="true"></span>
        <!-- 退出图标取自项目图标库（icons.json 的 logout），语义准确，不再凑 element 的图标 -->
        <el-button type="text" class="layout-logout" @click="handleLogout">
          <app-icon name="logout" :size="16" />退出登录
        </el-button>
      </div>
    </header>
    <div class="layout-main">
      <aside class="layout-aside">
        <app-nav />
      </aside>
      <main class="layout-body">
        <router-view />
      </main>
    </div>
  </div>
</template>

<script>
import AppNav from '@/components/AppNav.vue';
import { ROLE_NAME_MAP } from '@/constants';

export default {
  name: 'Layout',
  components: { AppNav },
  computed: {
    userInfo() {
      return this.$store.getters.userInfo || {};
    },
    /** 角色标签：多角色用「 / 」连接，优先取接口角色名，内置角色名兜底 */
    roleLabel() {
      const roles = this.userInfo.roles || [];
      if (!roles.length) {
        return '未分配角色';
      }
      return roles
        .map(role => role.roleName || ROLE_NAME_MAP[role.roleCode] || role.roleCode)
        .join(' / ');
    },
    userLabel() {
      // 绑定人员显示姓名，未绑定人员的管理员显示登录账号
      return this.userInfo.personName || this.userInfo.username || '';
    }
  },
  created() {
    // 刷新页面时同步一次最新权限（角色/权限调整后无需重新登录，刷新即可生效）
    this.$store.dispatch('fetchMe').then(res => {
      if (res && res.code === 200 && this.$store.getters.userInfo && this.$store.getters.userInfo.mustChangePwd) {
        this.$router.replace('/change-password');
      }
    }).catch(() => {});
  },
  methods: {
    handleLogout() {
      this.$confirm('确认退出登录？', '提示', { type: 'warning' })
        .then(() => {
          this.$store.dispatch('logout').then(() => {
            this.$router.replace('/login');
          });
        })
        .catch(() => {});
    }
  }
};
</script>

<style scoped>
/* 顶栏：白底 + 1px neutral-200 下边线（ui.md §5.2；主色仅用于 Logo 与选中标识） */
.layout {
  display: flex;
  flex-direction: column;
  height: 100%;
}

.layout-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex: 0 0 var(--header-height);
  height: var(--header-height);
  padding: 0 var(--space-6);
  color: var(--color-neutral-900);
  background-color: var(--color-neutral-0);
  border-bottom: 1px solid var(--color-neutral-200);
  z-index: 100;
}

.layout-brand {
  font-size: var(--text-h4);
  line-height: var(--lh-h4);
  font-weight: 600;
  color: var(--color-neutral-900);
}

.layout-user {
  display: flex;
  align-items: center;
  gap: var(--space-3);
  font-size: var(--text-sm);
  color: var(--color-neutral-600);
}

/* 用户名：仅成员有值，字重比角色标签高一级，形成「谁 + 什么身份」的层次 */
.layout-name {
  font-size: var(--text-sm);
  line-height: var(--lh-sm);
  font-weight: 500;
  color: var(--color-neutral-800);
}

/* 角色标签：对齐 ui.md §7.8 的 Tag（高 20–22px、radius-xs、浅底深字） */
.layout-role {
  display: inline-flex;
  align-items: center;
  height: 22px;
  padding: 0 var(--space-2);
  font-size: var(--text-caption);
  line-height: 1;
  color: var(--color-neutral-600);
  background-color: var(--color-neutral-100);
  border-radius: var(--radius-xs);
  white-space: nowrap;
}

/* 身份信息与操作之间的竖分隔，避免「系统管理员 退出登录」挤成一句话 */
.layout-divider {
  width: 1px;
  height: var(--space-4);
  background-color: var(--color-neutral-200);
}

/*
 * 退出登录：主题里 .el-button--text 统一是 24px 高（与表格行内文字按钮一致），
 * 顶栏需要的是 ui.md §7.1 的 32px 主操作点击区。这里恢复 32px 高并给足左右内边距。
 * 用层级选择器压过主题的 .el-button--text，别再靠 !important。
 * 底边 2px 与主题 .el-button 的汉字光学补偿保持一致（见 element-theme.css 按钮段），
 * 少了它这个按钮的文字会比旁边高 1px。
 */
.layout-user .layout-logout {
  display: inline-flex;
  align-items: center;
  height: 32px;
  padding: 0 var(--space-3) 2px;
  font-size: var(--text-sm);
  color: var(--color-neutral-600);
  border-radius: var(--radius-md);
}

/* hover 用中性灰底而非主色底：退出是次要操作，不该抢主色的注意力 */
.layout-user .layout-logout:hover,
.layout-user .layout-logout:focus {
  color: var(--color-neutral-800);
  background-color: var(--color-neutral-100);
}

/* 图标与文字的间距按 ui.md §14.2 取 8px；el-button 把内容包在 span 里，用 gap 不生效，
   直接给图标加右外边距 */
.layout-user .layout-logout .app-icon {
  margin-right: var(--space-2);
}

.layout-main {
  display: flex;
  flex: 1;
  min-height: 0;
}

/* 侧栏：展开 240px（ui.md §5.2），底色 neutral-50 */
.layout-aside {
  flex: 0 0 var(--aside-width);
  width: var(--aside-width);
  overflow-y: auto;
  background-color: var(--color-neutral-50);
  border-right: 1px solid var(--color-neutral-200);
}

.layout-body {
  flex: 1;
  min-width: 0;
  overflow: auto;
  /* 内边距由页面自己的 .page 负责，这里再加会双倍留白 */
  padding: 0;
  background-color: var(--color-neutral-25);
}
</style>
