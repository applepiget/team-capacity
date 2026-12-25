// 菜单选择的唯一来源是路由表：新增模块只需在 router 里加一条带 meta 的记录，菜单自动出现。
// 禁止另建一份菜单数组——那会让「加一个模块」变成改两处，两处早晚不一致。

// 无 order 的路由排在最后，保证新增路由不会插到别的模块中间
const DEFAULT_ORDER = 999;

function byOrder(a, b) {
  return a.order - b.order;
}

function toMenuNode(route) {
  const meta = route.meta || {};
  return {
    path: '/' + String(route.path).replace(/^\//, ''),
    name: route.name,
    title: meta.title || '',
    // 有子项时，父级（如「任务管理」）在菜单里是分组标题，点进去的入口改叫 menuTitle
    menuTitle: meta.menuTitle || meta.title || '',
    icon: meta.icon || '',
    badge: meta.badge || '',
    group: meta.group || '',
    // 可见所需权限点（满足其一即可）；null / 空数组 = 不限权限点
    permissions: meta.permissions || null,
    // 页面级角色准入（满足其一即可）；null / 空数组 = 不限角色
    roles: meta.roles || null,
    order: typeof meta.order === 'number' ? meta.order : DEFAULT_ORDER,
    selfAllowed: true,
    children: []
  };
}

/**
 * 由 Layout 的子路由构建两级菜单树。
 * 一级：没有 meta.group 的路由；二级：meta.group 指向一级路由的 name。
 */
export function buildMenuTree(childRoutes) {
  const nodes = (childRoutes || [])
    .filter(route => !(route.meta && route.meta.hidden))
    .map(toMenuNode);

  const roots = nodes.filter(node => !node.group).sort(byOrder);
  roots.forEach(root => {
    root.children = nodes.filter(node => node.group === root.name).sort(byOrder);
  });
  return roots;
}

function allow(node, permissions, roles) {
  const required = node.permissions;
  if (required && required.length) {
    const owned = permissions || [];
    if (!required.some(code => owned.indexOf(code) > -1)) {
      return false;
    }
  }
  const requiredRoles = node.roles;
  if (requiredRoles && requiredRoles.length) {
    const owned = (roles || []).map(role => role.roleCode || role);
    if (!requiredRoles.some(code => owned.indexOf(code) > -1)) {
      return false;
    }
  }
  return true;
}

/**
 * 按权限点与页面级角色准入过滤菜单：
 * - 自身权限与角色均满足 → selfAllowed=true；
 * - 父级自身不可见但仍有可见子项（如账号/角色权限只有其一）→ 保留父级用于分组，AppNav 不渲染父级自身入口；
 * - 自身与子项都不可见 → 整项过滤。
 * 返回新对象，不修改传入的树。
 */
export function filterByPermissions(tree, permissions, roles) {
  const result = [];
  (tree || []).forEach(node => {
    const selfAllowed = allow(node, permissions, roles);
    const children = (node.children || []).filter(child => allow(child, permissions, roles));
    if (!selfAllowed && children.length === 0) {
      return;
    }
    result.push(Object.assign({}, node, { selfAllowed, children }));
  });
  return result;
}

/**
 * 当前用户登录后的落地页：菜单里第一个可访问的页面（父级自身不可见时取第一个可见子项）。
 * 不要硬编码 /person —— 权限一变硬编码会把人踢进死循环。
 */
export function firstAccessiblePath(tree, permissions, roles) {
  const visible = filterByPermissions(tree, permissions, roles);
  for (let i = 0; i < visible.length; i++) {
    const node = visible[i];
    if (node.selfAllowed) {
      return node.path;
    }
    if (node.children && node.children.length) {
      return node.children[0].path;
    }
  }
  return '/login';
}
