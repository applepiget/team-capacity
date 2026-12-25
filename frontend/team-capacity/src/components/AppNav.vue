<template>
  <el-menu
    class="app-nav"
    :default-active="activeMenu"
    :router="true"
  >
    <template v-for="item in visibleMenu">
      <!-- 无子项：直接是一个可点菜单项 -->
      <el-menu-item v-if="item.children.length === 0" :key="item.path" :index="item.path">
        <app-icon v-if="item.icon" :name="item.icon" :size="20" />
        <span slot="title">{{ item.title }}</span>
      </el-menu-item>

      <!-- 有子项：父级作分组标题，它自身的页面作为第一个子项，避免「分组标题点了没反应」 -->
      <el-submenu v-else :key="item.name" :index="item.name">
        <template slot="title">
          <app-icon v-if="item.icon" :name="item.icon" :size="20" />
          <span>{{ item.title }}</span>
        </template>
        <!-- 父级自身无权限时（如仅有账号管理无系统配置），只显示可见子项，不渲染父级自身入口 -->
        <el-menu-item v-if="item.selfAllowed" :index="item.path">
          <span slot="title">{{ item.menuTitle }}</span>
        </el-menu-item>
        <el-menu-item v-for="child in item.children" :key="child.path" :index="child.path">
          <span slot="title">
            {{ child.title }}
            <span v-if="child.badge" class="app-nav-badge">{{ child.badge }}</span>
          </span>
        </el-menu-item>
      </el-submenu>
    </template>
  </el-menu>
</template>

<script>
import { buildMenuTree, filterByPermissions } from '@/router/menu';

export default {
  name: 'AppNav',
  data() {
    // 菜单树从路由表派生，路由改完菜单自动跟着变；此处只构建一次
    const childRoutes = (this.$router.options.routes || [])
      .reduce((acc, route) => acc.concat(route.children || []), []);
    return { tree: buildMenuTree(childRoutes) };
  },
  computed: {
    visibleMenu() {
      return filterByPermissions(this.tree, this.$store.getters.permissions, this.$store.getters.roles);
    },
    activeMenu() {
      // 详情页（/task/detail/:id）靠 meta.activeMenu 高亮所属列表项
      const meta = this.$route.meta || {};
      return meta.activeMenu || this.$route.path;
    }
  }
};
</script>

<style scoped>
.app-nav {
  width: 100%;
  border-right: none;
  background-color: transparent;
}

/* vue-loader 13 只认 >>>，::v-deep 是 vue-loader 15 的写法，用了不生效 */
.app-nav >>> .el-menu-item,
.app-nav >>> .el-submenu__title {
  height: 44px;
  line-height: 44px;
  font-size: var(--text-sm);
}

/* 图标库图标：element 的菜单项靠 line-height 做垂直居中，inline-flex 的 span 跟着走，
   这里只补间距（ui.md §14.2：图标与文字 6–8px）。用 >>> 穿透到 element 的菜单项里。 */
.app-nav >>> .app-icon {
  margin-right: var(--space-2);
}

/* 徽标：语义警告色浅底 + 深字（ui.md §7.8 Badge/Tag） */
.app-nav-badge {
  display: inline-block;
  margin-left: var(--space-1);
  padding: 0 var(--space-1);
  font-size: var(--text-caption);
  line-height: 16px;
  color: var(--color-warning);
  background-color: var(--color-warning-bg);
  border: 1px solid var(--color-warning-border);
  border-radius: var(--radius-xs);
  vertical-align: middle;
}
</style>
