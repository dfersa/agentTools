import axios from 'axios';
import { ElMessage } from 'element-plus';

/**
 * 统一 axios 实例。
 * 后端约定:业务响应体为 Result{code, msg, data},code=0 成功;
 * 204 无响应体;DAG 等契约端点返回裸 JSON(透传)。
 */
const http = axios.create({
  baseURL: '/api',
  timeout: 15000,
});

http.interceptors.response.use(
  (res) => {
    if (res.status === 204) {
      return null;
    }
    const body = res.data;
    if (body && typeof body === 'object' && 'code' in body) {
      if (body.code === 0) {
        return body.data;
      }
      const msg = body.msg || `业务错误(code=${body.code})`;
      ElMessage.error(msg);
      return Promise.reject(new Error(msg));
    }
    return body;
  },
  (err) => {
    const body = err.response ? err.response.data : null;
    const msg = (body && body.msg) || err.message || '网络异常';
    ElMessage.error(msg);
    return Promise.reject(err);
  },
);

export default http;
