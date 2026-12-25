<template>
  <!--
    span 而不是 svg：v-html 只能在 HTML 元素上安全注入（浏览器 HTML 解析器遇到 <svg> 会切到
    SVG 命名空间，子元素照旧正确创建）。直接把 v-html 挂在 <svg> 上不行，而用 render 函数手拼
    path 又要自己处理 namespace，这里用最不容易出错的一种。
  -->
  <span
    class="app-icon"
    :class="{ 'app-icon--spin': spin }"
    :style="sizeStyle"
    v-html="markup"
  ></span>
</template>

<script>
import ICONS from '@/assets/icons/icons.json';

// 三档尺寸来自 ui.md §14.2：行内 16 / 导航 20 / 空态与强调 24
const SIZE_ALIAS = { sm: 16, md: 20, lg: 24 };
const DEFAULT_SIZE = 16;

function escapeAttr(value) {
  return String(value)
    .replace(/&/g, '&amp;')
    .replace(/'/g, '&#39;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;');
}

export default {
  name: 'AppIcon',
  props: {
    // 名称取自 icons.json 的键，短横线命名（arrow-down），不是 element 的 el-icon-xxx
    name: { type: String, required: true },
    // 16 / 20 / 24 或 'sm' / 'md' / 'lg'
    size: { type: [Number, String], default: DEFAULT_SIZE },
    // 传了 label 表示图标本身承载语义（如状态图标），渲染成 role=img；
    // 不传则视为装饰，aria-hidden 避免读屏重复朗读
    label: { type: String, default: '' },
    spin: { type: Boolean, default: false }
  },
  computed: {
    definition() {
      return ICONS.icons[this.name] || null;
    },
    px() {
      const raw = this.size;
      if (typeof raw === 'number') {
        return raw;
      }
      return SIZE_ALIAS[raw] || Number(raw) || DEFAULT_SIZE;
    },
    sizeStyle() {
      return { width: this.px + 'px', height: this.px + 'px' };
    },
    markup() {
      const definition = this.definition;
      if (!definition) {
        return '';
      }
      // 属性一律用单引号：icons.json 里的 body 也是单引号，风格统一且不用转义
      const a11y = this.label
        ? "role='img' aria-label='" + escapeAttr(this.label) + "'"
        : "aria-hidden='true' focusable='false'";
      return (
        "<svg viewBox='0 0 " + ICONS.grid + ' ' + ICONS.grid +
        "' fill='none' stroke='currentColor' stroke-width='" + ICONS.strokeWidth +
        "' stroke-linecap='round' stroke-linejoin='round' " + a11y + '>' +
        definition.body +
        '</svg>'
      );
    }
  },
  created() {
    this.warnIfUnknown(this.name);
  },
  watch: {
    name(next) {
      this.warnIfUnknown(next);
    }
  },
  methods: {
    // 写错图标名是静默失败（页面空白一块），开发期必须吵出来
    warnIfUnknown(name) {
      if (process.env.NODE_ENV !== 'production' && !ICONS.icons[name]) {
        console.warn(
          '[AppIcon] 图标「' + name + '」未在 icons.json 登记，已渲染为空。' +
          '可用图标见 docs/design/ui/icons.html'
        );
      }
    }
  }
};
</script>

<style scoped>
.app-icon {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  flex: none;
  vertical-align: middle;
  /* 颜色由父级 color 决定，stroke 用的是 currentColor */
}

/*
 * v-html 注入的 svg 不带 scoped 的 data-v 属性，普通后代选择器匹配不到，
 * 必须用 >>> 穿透（vue-loader 13 只认它，::v-deep 是 15 的写法）
 */
.app-icon >>> svg {
  display: block;
  width: 100%;
  height: 100%;
}

.app-icon--spin >>> svg {
  animation: app-icon-spin 900ms linear infinite;
}

@keyframes app-icon-spin {
  to {
    transform: rotate(360deg);
  }
}
</style>
