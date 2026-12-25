import request from '@/plugins/axios';

/**
 * 二进制下载工具：模板 / 任务导出 / 全量备份三处共用。
 *
 * 为什么不能直接用 axios 拿 blob 就存：
 * 1) 失败时后端返回的是 **JSON 信封 + HTTP 200**（ADR-001），而请求的
 *    responseType 是 blob，拿到的 Blob 里装的其实是 JSON 文本；
 *    只看 HTTP 状态会把「导出超过 10000 行」当成成功，存下一个名字叫 .xlsx 的 json 文件。
 * 2) 文件名在 `Content-Disposition` 里（RFC 5987 编码），只有完整响应头才有。
 */

/**
 * 从 Content-Disposition 里取文件名，优先 RFC 5987 的 filename*。
 * @param {String} disposition 响应头
 * @param {String} fallback 兜底名
 * @returns {String} 文件名
 */
function parseFileName(disposition, fallback) {
  if (!disposition) {
    return fallback;
  }
  const utf8 = /filename\*=UTF-8''([^;]+)/i.exec(disposition);
  if (utf8 && utf8[1]) {
    try {
      return decodeURIComponent(utf8[1]);
    } catch (e) {
      // 编码异常时退到 ASCII 名，不要让「文件名解不出来」变成「下载失败」
    }
  }
  const plain = /filename="?([^";]+)"?/i.exec(disposition);
  return plain && plain[1] ? plain[1] : fallback;
}

/**
 * Blob → 文本。
 * 不用 blob.text()：它是较新的 API，本项目要兼容内网的低版本 Chromium。
 * @param {Blob} blob 二进制
 * @returns {Promise<String>} 文本
 */
function blobToText(blob) {
  return new Promise((resolve, reject) => {
    const reader = new FileReader();
    reader.onload = () => resolve(reader.result);
    reader.onerror = () => reject(new Error('读取响应内容失败'));
    reader.readAsText(blob, 'utf-8');
  });
}

/**
 * 触发浏览器下载。
 * @param {Blob} blob 内容
 * @param {String} fileName 文件名
 */
function saveBlob(blob, fileName) {
  const url = window.URL.createObjectURL(blob);
  const link = document.createElement('a');
  link.href = url;
  link.download = fileName;
  document.body.appendChild(link);
  link.click();
  document.body.removeChild(link);
  // 必须释放：不释放的 blob URL 会一直占着内存，直到页面刷新
  window.URL.revokeObjectURL(url);
}

/**
 * 下载一个由后端生成的 xlsx。
 *
 * @param {String} url 接口路径
 * @param {Object} data 请求体，无入参传 {}
 * @param {String} fallbackName 响应头缺文件名时用的兜底名
 * @returns {Promise<void>} 成功即已触发下载；失败 reject(Error)，message 可直接展示
 */
export default function downloadFile(url, data, fallbackName) {
  return request({
    url,
    method: 'post',
    data: data || {},
    responseType: 'blob'
  }).then(response => {
    const blob = response.data;
    const contentType = (response.headers && response.headers['content-type']) || blob.type || '';
    if (contentType.indexOf('json') >= 0) {
      return blobToText(blob).then(text => {
        let envelope = {};
        try {
          envelope = JSON.parse(text);
        } catch (e) {
          envelope = {};
        }
        throw new Error(envelope.msg || '文件生成失败，请稍后重试');
      });
    }
    saveBlob(blob, parseFileName(response.headers && response.headers['content-disposition'], fallbackName));
    return null;
  });
}
