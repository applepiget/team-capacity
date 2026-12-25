import { changePassword, getMe, login, logout } from '@/api/authApi';
import { CODE_SUCCESS, STORAGE_TOKEN, STORAGE_USER } from '@/constants';

/**
 * 安全读取本地身份，避免脏数据导致 JSON 解析中断
 * @returns {Object|null}
 */
function readStoredUser() {
  try {
    const raw = window.localStorage.getItem(STORAGE_USER);
    return raw ? JSON.parse(raw) : null;
  } catch (e) {
    return null;
  }
}

/**
 * 把登录 / me 接口返回的数据转成本地 userInfo（不含令牌）
 * @param {Object} data 接口 data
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

const state = {
  token: window.localStorage.getItem(STORAGE_TOKEN) || '',
  userInfo: readStoredUser()
};

const getters = {
  token: state => state.token,
  userInfo: state => state.userInfo,
  isLogin: state => !!state.token,
  permissions: state => (state.userInfo && state.userInfo.permissions) || [],
  roles: state => (state.userInfo && state.userInfo.roles) || [],
  /**
   * 是否拥有某权限点（唯一的按钮/操作权限判断入口）
   * @param {String} code 权限点编码（见 constants.PERM）
   * @returns {Boolean}
   */
  hasPermission: state => code => {
    const list = (state.userInfo && state.userInfo.permissions) || [];
    return !!code && list.indexOf(code) > -1;
  },
  /**
   * 是否拥有给定权限点之一
   * @param {Array<String>} codes 权限点编码数组
   * @returns {Boolean}
   */
  hasAnyPermission: (state, getters) => codes =>
    (codes || []).some(code => getters.hasPermission(code)),
  /**
   * 是否拥有某角色（按启用角色编码；用于身份展示与页面级角色准入，如主观评价页）
   * @param {String} code 角色编码
   * @returns {Boolean}
   */
  hasRole: state => code => {
    const roles = (state.userInfo && state.userInfo.roles) || [];
    return !!code && roles.some(role => role.roleCode === code);
  },
  isTeamLeader: (state, getters) => getters.hasRole('team_leader'),
  /** 数据范围是否为全部数据（ALL 可操作任意任务） */
  hasDataScopeAll: state => !!state.userInfo && state.userInfo.dataScope === 'ALL',
  /** 顶栏展示名：绑定人员姓名优先，否则账号名 */
  displayName: state => {
    if (!state.userInfo) {
      return '';
    }
    return state.userInfo.personName || state.userInfo.username || '';
  }
};

const mutations = {
  SET_LOGIN(state, payload) {
    state.token = payload.token;
    state.userInfo = payload.userInfo;
    window.localStorage.setItem(STORAGE_TOKEN, payload.token);
    window.localStorage.setItem(STORAGE_USER, JSON.stringify(payload.userInfo));
  },
  SET_USER_INFO(state, userInfo) {
    state.userInfo = userInfo;
    window.localStorage.setItem(STORAGE_USER, JSON.stringify(userInfo));
  },
  CLEAR_LOGIN(state) {
    state.token = '';
    state.userInfo = null;
    window.localStorage.removeItem(STORAGE_TOKEN);
    window.localStorage.removeItem(STORAGE_USER);
  }
};

const actions = {
  /**
   * 账号密码登录：仅把接口成功结果落到本地，失败由调用方按 code/msg 处理
   * @param {Object} context Vuex 上下文
   * @param {Object} payload { username, password }
   * @returns {Promise<Object>} 接口原始信封
   */
  login({ commit }, payload) {
    return login(payload).then(res => {
      if (res.code === CODE_SUCCESS) {
        commit('SET_LOGIN', {
          token: res.data.token,
          userInfo: toUserInfo(res.data)
        });
      }
      return res;
    });
  },

  /**
   * 拉取当前用户最新权限（刷新页面时同步一次；角色/权限调整后下一次操作即生效）
   * @param {Object} context Vuex 上下文
   * @returns {Promise<Object>} 接口原始信封
   */
  fetchMe({ commit }) {
    return getMe().then(res => {
      if (res.code === CODE_SUCCESS) {
        commit('SET_USER_INFO', toUserInfo(res.data));
      }
      return res;
    });
  },

  /**
   * 修改本人密码：成功后清本地登录态（旧令牌已失效，需重新登录）
   * @param {Object} context Vuex 上下文
   * @param {Object} payload { oldPassword, newPassword }
   * @returns {Promise<Object>} 接口原始信封
   */
  changePassword({ commit }, payload) {
    return changePassword(payload).then(res => {
      if (res.code === CODE_SUCCESS) {
        commit('CLEAR_LOGIN');
      }
      return res;
    });
  },

  /**
   * 退出登录：调登出接口（仅记日志）后清本地
   * @param {Object} context Vuex 上下文
   * @returns {Promise<void>}
   */
  logout({ commit }) {
    return logout()
      .catch(() => {})
      .then(() => {
        commit('CLEAR_LOGIN');
      });
  },

  /**
   * 清本地登录态（令牌失效拦截、改密成功时使用）
   * @param {Object} context Vuex 上下文
   */
  clearLogin({ commit }) {
    commit('CLEAR_LOGIN');
  }
};

export default {
  state,
  getters,
  mutations,
  actions
};
