import Vue from 'vue';
import Router, { isNavigationFailure, NavigationFailureType } from 'vue-router';
import Layout from '@/views/Layout.vue';
import store from '@/store';
import { PERM, ROLE_MANAGER, ROLE_TEAM_LEADER, ROLE_VIEWER } from '@/constants';
import { buildMenuTree, firstAccessiblePath } from '@/router/menu';

Vue.use(Router);

// 注：原「未实现模块共用一个占位页」的 const 已随 /capacity/trend 落地而移除。
// ModulePlaceholder.vue 组件保留 —— 后续新增模块（如 M-06 数据交换）未开工时仍可临时指向它。

/**
 * 业务路由（Layout 的子路由）
 * meta 字段约定：
 *   title      浏览器标题 + 菜单一级名称
 *   menuTitle  有子项时，父级自身页面在菜单里的名称
 *   icon       图标名（取自 src/assets/icons/icons.json，用 <app-icon :name> 渲染）；
 *              不是 element 的 el-icon-xxx 类名
 *   group      归到哪个一级菜单（值为一级路由的 name）
 *   badge      菜单右侧角标，**只给未开工的占位页用**（页面一旦落地必须删掉，
 *              否则角标会长期挂在已完成的菜单上，变成"骗人的进度"）
 *   permissions 可见所需权限点（满足其一即可，取自 constants.PERM），缺省为登录可见
 *   hidden     不进菜单（详情页等）
 *   activeMenu 详情页高亮哪个菜单项
 *   order      菜单排序，缺省排最后
 */
export const appRoutes = [
  {
    path: 'person',
    name: 'PersonList',
    component: () => import('@/views/person/PersonList.vue'),
    meta: { title: '人员管理', icon: 'person', permissions: [PERM.PERSON_VIEW], order: 10 }
  },
  {
    // 任务管理已合并到「产能管理」菜单下：保留 /task 路径，菜单作为产能管理的子项「任务列表」
    path: 'task',
    name: 'TaskList',
    component: () => import('@/views/task/TaskList.vue'),
    meta: {
      title: '任务列表',
      group: 'Capacity',
      permissions: [PERM.TASK_VIEW],
      order: 31,
      summary: '任务列表、新建与工作管理'
    }
  },
  {
    path: 'task/detail/:id',
    name: 'TaskDetail',
    component: () => import('@/views/task/TaskDetail.vue'),
    meta: { title: '任务详情', permissions: [PERM.TASK_VIEW], hidden: true, activeMenu: '/task' }
  },
  {
    path: 'delivery',
    name: 'Delivery',
    component: () => import('@/views/task/DeliveryPage.vue'),
    meta: { title: '版本交付', group: 'Capacity', permissions: [PERM.DELIVERY_VIEW], order: 32, summary: '按版本统计交付情况' }
  },
  {
    path: 'milestone',
    name: 'Milestone',
    component: () => import('@/views/task/MilestonePage.vue'),
    meta: { title: '里程碑提醒', group: 'Capacity', permissions: [PERM.MILESTONE_VIEW], order: 33, summary: 'N 天内到期里程碑' }
  },
  {
    path: 'capacity',
    name: 'Capacity',
    component: () => import('@/views/capacity/CapacityPage.vue'),
    meta: {
      title: '产能管理',
      menuTitle: '产能总览',
      icon: 'capacity',
      permissions: [PERM.CAPACITY_VIEW],
      order: 30
    }
  },
  {
    // 人员负载页面已删除：旧链接保留重定向到产能总览，避免收藏地址跳到无关页面
    path: 'capacity/load',
    redirect: '/capacity',
    meta: { hidden: true }
  },
  {
    // PRD §12：月度产能趋势面向系统管理员
    path: 'capacity/trend',
    name: 'CapacityTrend',
    component: () => import('@/views/capacity/TrendPage.vue'),
    meta: { title: '月度趋势', group: 'Capacity', permissions: [PERM.CAPACITY_TREND_VIEW], order: 34, summary: '≤12 个月产能趋势' }
  },
  {
    path: 'config',
    name: 'Config',
    component: () => import('@/views/config/ConfigPage.vue'),
    meta: {
      title: '系统配置',
      icon: 'config',
      permissions: [PERM.CONFIG_MANAGE],
      order: 40
    }
  },
  {
    path: 'role',
    name: 'RoleList',
    component: () => import('@/views/role/RoleList.vue'),
    meta: {
      title: '角色权限',
      group: 'Config',
      permissions: [PERM.ROLE_MANAGE],
      order: 41,
      summary: '角色与权限点配置'
    }
  },
  {
    path: 'account',
    name: 'AccountList',
    component: () => import('@/views/account/AccountList.vue'),
    meta: {
      title: '账号管理',
      group: 'Config',
      permissions: [PERM.ACCOUNT_MANAGE],
      order: 42,
      summary: '账号与角色分配'
    }
  },
  {
    // M-08 条线管理：条线排名全员可见（仅需登录），主观评价按角色准入，设置按权限点收紧
    path: 'line',
    name: 'LineOverview',
    component: () => import('@/views/line/LineOverview.vue'),
    meta: { title: '条线管理', menuTitle: '条线排名', icon: 'shield', order: 35 }
  },
  {
    // 主观评价不再单独占菜单页：并入「条线排名」左侧条线列表（仅系统管理员/团队负责人可见），
    // 旧链接 /line/evaluation 重定向到条线排名的评价视图，保证收藏与历史链接不失效。
    path: 'line/evaluation',
    redirect: () => ({ path: '/line', query: { view: 'evaluation' } }),
    meta: { hidden: true }
  },
  {
    path: 'line/contribution',
    name: 'LineContribution',
    component: () => import('@/views/line/LineContribution.vue'),
    meta: {
      title: '综合排名',
      group: 'LineOverview',
      roles: [ROLE_MANAGER, ROLE_TEAM_LEADER, ROLE_VIEWER],
      order: 37,
      summary: '贡献度与积分构成'
    }
  },
  {
    path: 'line/records',
    name: 'LineRecords',
    component: () => import('@/views/line/LineRecords.vue'),
    meta: {
      title: '记录中心',
      group: 'LineOverview',
      permissions: [PERM.LINE_RECORD_VIEW],
      order: 38,
      summary: '加减分记录追溯'
    }
  },
  {
    path: 'line/settings',
    name: 'LineSettings',
    component: () => import('@/views/line/LineSettings.vue'),
    meta: {
      title: '条线设置',
      group: 'LineOverview',
      permissions: [PERM.LINE_MANAGE],
      order: 39,
      summary: '维度维护与年度规则'
    }
  }
];

export const menuTree = buildMenuTree(appRoutes);

// 仅登记路由；登录 / 角色判定统一在 src/permission.js 的全局守卫里做
const router = new Router({
  mode: 'history',
  routes: [
    {
      path: '/login',
      name: 'Login',
      component: () => import('@/views/login/Login.vue'),
      meta: { title: '登录', public: true }
    },
    {
      // 强制改密 / 修改密码：独立页，不挂 Layout；需登录但不受 meta.permissions 限制
      path: '/change-password',
      name: 'ChangePassword',
      component: () => import('@/views/login/ChangePassword.vue'),
      meta: { title: '修改密码' }
    },
    {
      path: '/',
      component: Layout,
      // 落地页按权限算，不写死某个模块
      redirect: () => firstAccessiblePath(menuTree, store.getters.permissions),
      children: appRoutes
    },
    {
      path: '*',
      redirect: () => firstAccessiblePath(menuTree, store.getters.permissions)
    }
  ]
});

// vue-router 3.x：重复导航到当前路由（如重复点击当前高亮菜单项）会返回 rejected Promise，
// 未捕获时控制台报 NavigationDuplicated / Avoided redundant navigation。
// 这是「已经在目标页」的正常用户操作，不属于异常，这里统一把 repeated 类导航失败吞掉。
//
// 注意：el-menu 的 router 模式在点击菜单时会传回调（this.$router.push(route, () => {}, onError)），
// 走的是「带回调」分支——vue-router 会把重复导航错误交给 onError，而 element 的默认 onError 会
// console.error(error)，导致控制台仍报 NavigationDuplicated。因此回调分支也要过滤掉 repeated 错误。
function ignoreDuplicated(err, onReject) {
  if (isNavigationFailure(err, NavigationFailureType.duplicated)) {
    return undefined;
  }
  if (typeof onReject === 'function') {
    return onReject(err);
  }
  return undefined;
}

const originalPush = Router.prototype.push;
Router.prototype.push = function push(location, onResolve, onReject) {
  if (onResolve || onReject) {
    // 回调分支无 Promise 可 catch，只能包一层 onReject 过滤 repeated
    const wrappedReject = onReject
      ? err => ignoreDuplicated(err, onReject)
      : undefined;
    return originalPush.call(this, location, onResolve, wrappedReject);
  }
  return originalPush.call(this, location).catch(err => ignoreDuplicated(err));
};

const originalReplace = Router.prototype.replace;
Router.prototype.replace = function replace(location, onResolve, onReject) {
  if (onResolve || onReject) {
    const wrappedReject = onReject
      ? err => ignoreDuplicated(err, onReject)
      : undefined;
    return originalReplace.call(this, location, onResolve, wrappedReject);
  }
  return originalReplace.call(this, location).catch(err => ignoreDuplicated(err));
};

export default router;
