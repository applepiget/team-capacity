import Vue from 'vue';
import ElementUI from 'element-ui';
import 'element-ui/lib/theme-chalk/index.css';
import App from './App.vue';
import AppIcon from './components/AppIcon.vue';
import router from './router';
import store from './store';
import './permission';
// 顺序不可换：先 token，再覆盖 element 默认主题，最后全局基础样式
import './styles/tokens.css';
import './styles/element-theme.css';
import './styles/index.css';

Vue.use(ElementUI);
// 图标库全局注册：业务图标一律用 <app-icon name="xxx">，不用 el-icon-*（ui.md §14.2）
Vue.component('AppIcon', AppIcon);
Vue.config.productionTip = false;

// 全局错误兜底：避免单个组件异常导致白屏无提示
Vue.config.errorHandler = function (err) {
  console.error(err);
  Vue.prototype.$message.error('页面出现异常，请刷新后重试');
};

// 服务重启后旧标签页可能请求到已失效的 webpack chunk（404 / ChunkLoadError），
// 自动刷新一次加载新清单，避免控制台持续报错且页面停在旧版本
window.addEventListener('error', function (event) {
  var msg = (event && event.message) || '';
  if (msg.indexOf('Loading chunk') > -1 || msg.indexOf('ChunkLoadError') > -1) {
    window.location.reload();
  }
});

new Vue({
  el: '#app',
  router,
  store,
  render: h => h(App)
});
