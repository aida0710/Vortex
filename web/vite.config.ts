import react from '@vitejs/plugin-react';
import { defineConfig } from 'vite';

// 開発中は、APIとログインをBotのHTTPサーバー（既定は 8080 番）へ中継する
const BACKEND_URL = process.env.VORTEX_BACKEND_URL ?? 'http://localhost:8080';

export default defineConfig({
  plugins: [react()],
  server: {
    proxy: {
      '/api': BACKEND_URL,
      '/auth': BACKEND_URL,
    },
  },
});
