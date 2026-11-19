import { defineConfig } from 'vite';
import tailwindcss from '@tailwindcss/vite';
export default defineConfig({
  base: '/tools/haksapick/',
  plugins: [tailwindcss()],
  server: { proxy: { '/api': {
    target: process.env.CAMPUS_BACKEND_URL ?? 'http://localhost:8080',
    configure(proxy) {
      proxy.on('proxyRes', (upstream, request, response) => {
        if (request.url?.startsWith('/api/tools/haksapick/me/notifications/events')) {
          upstream.on('aborted', () => response.destroy());
        }
      });
    },
  } } },
});
