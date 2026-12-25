import axios from 'axios';
import { Message } from 'element-ui';
import store from '@/store';
import router from '@/router';

// ADR-010：统一走真实后端，不再保留 mock 双模式（原 ADR-007 已废止）
const service = axios.create({
  baseURL: '/',
  // 长任务兜底 15 分钟（frontend.md §5.5）
  timeout: 900000,
  headers: {
    'Content-Type': 'application/json;charset=UTF-8'
  }
});

// 请求拦截：统一注入令牌，业务代码不再手动塞头（frontend.md §5.3）
service.interceptors.request.use(
  config => {
    const token = store.getters.token;
    if (token) {
      config.headers.token = token;
    }
    return config;
  },
  error => Promise.reject(error)
);

// 响应拦截：不做「非 200 抛错」，只统一处理登录失效与网络异常
service.interceptors.response.use(
  response => {
    // 二进制下载（模板/导出/备份）原样返回整个 response：
    // 文件名在 Content-Disposition 里，只把 blob 交出去的话调用方拼不出文件名；
    // 且失败时后端返回的是 JSON 信封（此时 Blob 里装的是 JSON 文本），
    // 需要调用方拿 content-type 判断，见 utils/download.js
    if (response.config && response.config.responseType === 'blob') {
      return response;
    }
    const res = response.data || {};
    // 1009 登录态失效（令牌过期/停用/改密/人员离场）：清凭证并回登录页，业务侧无需重复处理
    if (res.code === 1009) {
      store.dispatch('clearLogin');
      if (router.currentRoute.path !== '/login') {
        router.replace({
          path: '/login',
          query: { redirect: router.currentRoute.fullPath }
        });
      }
    }
    return res;
  },
  error => {
    const message = error.response
      ? '请求失败（HTTP ' + error.response.status + '），请稍后重试'
      : '网络异常，请检查后端服务是否已启动';
    Message.error(message);
    return Promise.reject(error);
  }
);

export default service;
