import react from '@vitejs/plugin-react'
import { defineConfig } from 'vite'

// "npm run dev" sırasında /api istekleri bu backend'e gider; başka adres için API_URL ortam değişkeni verilir
const backend = process.env.API_URL ?? 'http://localhost:8080'

export default defineConfig({
  plugins: [react()],
  server: {
    proxy: { '/api': { target: backend, changeOrigin: true } },
  },
})
