import { defineConfig } from 'vite'
import react from '@vitejs/plugin-react'
import tailwindcss from '@tailwindcss/vite'

export default defineConfig({
  plugins: [react(), tailwindcss()],
  build: {
    chunkSizeWarningLimit: 2000, // Vega is large; this is a local app, so one bundle is fine
    // Spring Boot serves these files, so the UI and the API share one origin (no CORS needed).
    outDir: '../backend/src/main/resources/static',
    emptyOutDir: true,
  },
  server: {
    host: '127.0.0.1',
    port: 5173,
    // During development, Vite forwards /api calls to Spring Boot.
    proxy: {
      '/api': {
        target: 'http://127.0.0.1:8080',
        changeOrigin: true, // sends Host: 127.0.0.1:8080, which Spring accepts
        configure: (proxy) => {
          // The browser's Origin is http://127.0.0.1:5173, which Spring would reject.
          // The dev proxy is local only, so it drops the header.
          proxy.on('proxyReq', (proxyReq) => proxyReq.removeHeader('origin'))
        },
      },
    },
  },
})
