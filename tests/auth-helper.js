'use strict';

/**
 * 测试脚本登录辅助：账号密码登录（取代旧的角色选择式登录）。
 *
 * 测试账号仅预置在开发/测试库（不写入迁移脚本，生产不会出现）：
 *   admin    系统管理员（无绑定人员）
 *   member01 团队成员，绑定人员 1900000000000000001（张伟）
 *   member07 团队成员，绑定人员 1900000000000000007（吴强）
 *   viewer01 只读用户（无绑定人员）
 * 可通过环境变量覆盖：TEST_ADMIN_USER / TEST_ADMIN_PASSWORD / TEST_MEMBER_PASSWORD / TEST_VIEWER_PASSWORD。
 */

const ACCOUNTS = {
  manager: {
    username: process.env.TEST_ADMIN_USER || 'admin',
    password: process.env.TEST_ADMIN_PASSWORD || 'Admin@1234'
  },
  viewer: {
    username: process.env.TEST_VIEWER_USER || 'viewer01',
    password: process.env.TEST_VIEWER_PASSWORD || 'Viewer@1234'
  },
  member: {
    username: process.env.TEST_MEMBER_USER || 'member01',
    password: process.env.TEST_MEMBER_PASSWORD || 'Member@1234'
  },
  member07: {
    username: process.env.TEST_MEMBER07_USER || 'member07',
    password: process.env.TEST_MEMBER07_PASSWORD || 'Member@1234'
  }
};

/**
 * 构造登录入参
 * @param {string} role manager / viewer / member / member07
 * @param {string} [personId] 成员绑定人员；用于在 member / member07 之间选择对应测试账号
 * @returns {{username: string, password: string}}
 */
function loginPayload(role, personId) {
  if (role === 'member' && personId === '1900000000000000007') {
    return Object.assign({}, ACCOUNTS.member07);
  }
  return Object.assign({}, ACCOUNTS[role] || ACCOUNTS.manager);
}

/**
 * 把登录接口返回 data 转成前端 localStorage 的用户结构（与 store 的 toUserInfo 一致）
 * @param {Object} data 登录接口 data
 * @returns {Object} userInfo
 */
function toUserInfo(data) {
  return {
    userId: data.userId,
    username: data.username,
    personId: data.personId,
    personName: data.personName,
    roles: data.roles || [],
    permissions: data.permissions || [],
    dataScope: data.dataScope || 'OWN',
    mustChangePwd: !!data.mustChangePwd
  };
}

module.exports = { ACCOUNTS, loginPayload, toUserInfo };
