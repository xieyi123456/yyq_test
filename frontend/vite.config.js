import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'

export default defineConfig({
  plugins: [vue()],
  server: {
    port: 5173,
    proxy: {
      // Dev API proxy to the Spring Boot backend
      '/api': { target: 'http://localhost:8080', changeOrigin: true }
    }
  },
  build: {
    // Build straight into the backend's static folder so a single `mvn spring-boot:run`
    // can serve the whole app (optional; `npm run dev` is enough for development)
    outDir: '../backend/src/main/resources/static',
    emptyOutDir: true
  }
})
