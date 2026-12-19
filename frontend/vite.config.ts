import { defineConfig, loadEnv } from 'vite'
import vue from '@vitejs/plugin-vue'

export default defineConfig(({ mode }) => {
  const env = loadEnv(mode, '.', 'LVYIN_')
  const proxy = { '/api': env.LVYIN_API_TARGET || 'http://127.0.0.1:8080' }
  return {
    plugins: [vue()],
    server: { host: '127.0.0.1', proxy },
    preview: { host: '127.0.0.1', proxy },
  }
})

