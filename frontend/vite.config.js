import { defineConfig, loadEnv } from 'vite';
import react from '@vitejs/plugin-react';

// The console calls /api/*; the dev server forwards it to the Spring Boot backend,
// so the browser never makes a cross-origin request.
export default defineConfig(({ mode }) => {
  const env = loadEnv(mode, process.cwd(), '');
  const target = env.VITE_API_TARGET || 'http://localhost:8080';
  return {
    plugins: [react()],
    server: {
      port: 5173,
      proxy: {
        '/api': {
          target,
          changeOrigin: true,
          rewrite: (path) => path.replace(/^\/api/, ''),
        },
      },
    },
  };
});
