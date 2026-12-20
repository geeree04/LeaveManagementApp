import react from '@vitejs/plugin-react'
import { defineConfig } from 'vite'

// https://vite.dev/config/
export default defineConfig({
  plugins: [react()],
  server: {
    // During `npm run dev`, send /api calls to a backend running on this machine.
    proxy: { '/api': 'http://localhost:8080' },
  },
})
