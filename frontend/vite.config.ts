import { defineConfig, loadEnv } from 'vite'
import react from '@vitejs/plugin-react'
import tailwind from '@tailwindcss/vite'

export default defineConfig(({ mode }) => {
  const env = loadEnv(mode, '.', 'SMARTMIGRATE_')
  const backend = env.SMARTMIGRATE_API_TARGET || 'http://127.0.0.1:8080'
  const proxy = { '/api': backend, '/swagger-ui': backend, '/v3': backend }

  return {
    plugins: [react(), tailwind()],
    server: { host: '127.0.0.1', proxy },
    preview: { host: '127.0.0.1', proxy },
  }
})
