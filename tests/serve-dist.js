/**
 * 用生产产物（frontend/team-capacity/dist）起一个「静态 + 反向代理」小服务，供 ui-exchange.js 验证。
 *
 * 为什么需要它：dev server 跑的是 webpack 内存产物，和 dist 是两条链路。
 * dist 里 chunk 哈希、懒加载路径、代码压缩都变了，只 grep 字符串证明不了「页面能跑」。
 * 这个服务按 nginx 的方式做两件事——静态托管 + `/udp-aplt/**` 反代到 8081——让无头浏览器
 * 对着真产物跑一遍 P01~P06。
 *
 * 用法：node tests/serve-dist.js   （默认 8090，可用 PORT 环境变量改）
 */

const http = require('http');
const fs = require('fs');
const path = require('path');

const DIST = path.join(__dirname, '..', 'frontend', 'team-capacity', 'dist');
const BACKEND = { host: '127.0.0.1', port: 8081 };
const PORT = Number(process.env.PORT || 8090);

const MIME = {
  '.html': 'text/html; charset=utf-8',
  '.js': 'application/javascript; charset=utf-8',
  '.css': 'text/css; charset=utf-8',
  '.json': 'application/json; charset=utf-8',
  '.png': 'image/png',
  '.jpg': 'image/jpeg',
  '.svg': 'image/svg+xml',
  '.woff': 'font/woff',
  '.woff2': 'font/woff2',
  '.ttf': 'font/ttf',
  '.eot': 'application/vnd.ms-fontobject',
  '.ico': 'image/x-icon'
};

function proxy(req, res) {
  const upstream = http.request(
    { host: BACKEND.host, port: BACKEND.port, path: req.url, method: req.method, headers: req.headers },
    upRes => {
      res.writeHead(upRes.statusCode, upRes.headers);
      upRes.pipe(res);
    }
  );
  upstream.on('error', err => {
    res.writeHead(502, { 'Content-Type': 'application/json; charset=utf-8' });
    res.end(JSON.stringify({ code: 5001, msg: '后端不可达：' + err.message }));
  });
  req.pipe(upstream);
}

const server = http.createServer((req, res) => {
  // 接口走代理，与 nginx 的 location /udp-aplt/ 等价
  if (req.url.indexOf('/udp-aplt/') === 0) {
    proxy(req, res);
    return;
  }

  const urlPath = decodeURIComponent(req.url.split('?')[0]);
  let file = path.join(DIST, urlPath);
  // history 模式回退：非静态资源一律给 index.html（路由由前端接管）
  if (!fs.existsSync(file) || fs.statSync(file).isDirectory()) {
    file = path.join(DIST, 'index.html');
  }
  if (!fs.existsSync(file)) {
    res.writeHead(404, { 'Content-Type': 'text/plain; charset=utf-8' });
    res.end('dist 不存在，请先 npm run build');
    return;
  }
  res.writeHead(200, { 'Content-Type': MIME[path.extname(file)] || 'application/octet-stream' });
  fs.createReadStream(file).pipe(res);
});

server.listen(PORT, () => {
  console.log('dist 预览服务已启动：http://127.0.0.1:' + PORT + '  (接口反代 → 127.0.0.1:' + BACKEND.port + ')');
});
