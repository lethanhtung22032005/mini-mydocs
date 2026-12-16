/// <reference types="vitest/config" />
import tailwindcss from '@tailwindcss/vite'
import react from '@vitejs/plugin-react'
import { defineConfig, loadEnv } from 'vite'

export default defineConfig(({ mode }) => {
  const env = loadEnv(mode, '.', '')
  return {
    plugins: [react(), tailwindcss()],
    server: {
      // Cùng origin với backend nên cookie refresh_token hoạt động, không cần CORS
      proxy: { '/api': env.API_TARGET || 'http://localhost:8080' },
    },
    test: { environment: 'jsdom', setupFiles: ['src/test-setup.ts'], testTimeout: 15000 },
  }
})
