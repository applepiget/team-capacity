import router, { menuTree } from '@/router';
import store from '@/store';
import { firstAccessiblePath } from '@/router/menu';

// 登录 / 权限判定唯一入口（frontend.md §8）：页面内不得再写重复鉴权
// 落地页按权限从菜单里取，不硬编码 /person，否则权限一变就跳进死循环
function homePath() {
  return firstAccessiblePath(menuTree, store.getters.permissions, store.getters.roles);
}

router.beforeEach((to, from, next) => {
  const home = homePath();

  if (to.meta && to.meta.public) {
    // 已登录访问登录页：能进系统就回首页，避免拿到令牌后还能退回登录
    if (store.getters.isLogin && to.path === '/login') {
      if (home !== '/login') {
        next({ path: home });
        return;
      }
      // 已登录但没有任何菜单权限：留在登录页，避免原地重定向死循环
      next();
      return;
    }
    next();
    return;
  }
  if (!store.getters.isLogin) {
    next({ path: '/login', query: { redirect: to.fullPath } });
    return;
  }
  // 强制改密：除改密页外一律先跳改密页
  if (store.getters.userInfo && store.getters.userInfo.mustChangePwd && to.path !== '/change-password') {
    next({ path: '/change-password' });
    return;
  }
  if (to.path === '/change-password') {
    next();
    return;
  }
  const permissions = (to.meta && to.meta.permissions) || [];
  if (permissions.length && !store.getters.hasAnyPermission(permissions)) {
    // 目标就是落地页却无权访问，说明 meta.permissions 配错了，直接放行并留痕，避免无限重定向
    if (to.path === home) {
      console.warn('[permission] 落地页自身无权限，请检查路由 meta.permissions:', to.path, permissions);
      next();
      return;
    }
    next({ path: home });
    return;
  }
  // 页面级角色准入（如主观评价页仅系统管理员与团队负责人可访问）
  const roles = (to.meta && to.meta.roles) || [];
  if (roles.length && !roles.some(code => store.getters.hasRole(code))) {
    if (to.path === home) {
      console.warn('[permission] 落地页角色不满足，请检查路由 meta.roles:', to.path, roles);
      next();
      return;
    }
    next({ path: home });
    return;
  }
  next();
});

router.afterEach(to => {
  document.title = (to.meta && to.meta.title ? to.meta.title + ' - ' : '') + '团队开发任务与产能管理系统';
});
