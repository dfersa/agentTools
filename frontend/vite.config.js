import { defineConfig } from 'vite';
import vue from '@vitejs/plugin-vue';

// 开发服务器:5173,/api 反代到后端 8700(免 CORS)
export default defineConfig({
  plugins: [vue()],
  server: {
    port: 5173,
    proxy: {
      '/api': {
        target: 'http://localhost:8700',
        changeOrigin: true,
      },
    },
  },
});
