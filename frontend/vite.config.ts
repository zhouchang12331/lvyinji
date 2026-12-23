import { defineConfig, loadEnv, type ProxyOptions } from 'vite'
import vue from '@vitejs/plugin-vue'

export default defineConfig(({ mode }) => {
  const env = loadEnv(mode, '.', 'LVYIN_')
  const proxy: Record<string, string | ProxyOptions> = { '/api': env.LVYIN_API_TARGET || 'http://127.0.0.1:8080' }
  if (env.LVYIN_AMAP_SECURITY_CODE?.trim()) {
    proxy['^/_AMapService/v[35]/(?:place/text|geocode/regeo|assistant/coordinate/convert)(?:\\?|$)'] = {
      target: 'https://restapi.amap.com',
      changeOrigin: true,
      rewrite: path => {
        const url = new URL(path, 'http://localhost')
        url.searchParams.set('jscode', env.LVYIN_AMAP_SECURITY_CODE.trim())
        return url.pathname.replace('/_AMapService', '') + url.search
      },
    }
  }
  return {
    plugins: [vue()],
    server: { host: '127.0.0.1', proxy },
    preview: { host: '127.0.0.1', proxy },
  }
})

