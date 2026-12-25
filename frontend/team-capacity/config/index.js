'use strict';

const path = require('path');

module.exports = {
  dev: {
    // 开发服务监听地址
    host: 'localhost',
    port: 8080,
    // 自动打开浏览器
    autoOpenBrowser: false,
    assetsSubDirectory: 'static',
    assetsPublicPath: '/',
    // 后端代理：/udp-aplt/** 统一转发到本地后端 8081（ADR-010：前端只接真实后端）
    proxyTable: {
      '/udp-aplt': {
        target: 'http://localhost:8081',
        changeOrigin: true
      }
    },
    // 开发环境样式内联，便于热更新
    cssSourceMap: false
  },

  build: {
    index: path.resolve(__dirname, '../dist/index.html'),
    assetsRoot: path.resolve(__dirname, '../dist'),
    assetsSubDirectory: 'static',
    assetsPublicPath: '/',
    productionSourceMap: false,
    // 产物 >10KB 才单独出文件，避免碎图过多请求
    productionGzip: false
  }
};
