import react from '@vitejs/plugin-react'
import { defineConfig } from 'vitest/config'

// https://vite.dev/config/
export default defineConfig({
  plugins: [react()],
  build: {
    // `npm run build` writes the finished dashboard into Spring Boot's static folder, so the
    // backend serves it at "/" next to the API: one server, one port. That folder is
    // generated output (git-ignored) and is emptied on every build, so never hand-edit it.
    outDir: '../backend/src/main/resources/static',
    emptyOutDir: true,
  },
  server: {
    port: 5173,
    // During development the page is served from :5173 and the API from :8080.
    // Proxying /api through Vite makes the browser see one origin, so no CORS
    // configuration is needed on the backend (and none is left open by accident).
    proxy: {
      '/api': 'http://localhost:8080',
    },
  },
  test: {
    environment: 'jsdom',
    include: ['src/**/*.test.{ts,tsx}'],
    setupFiles: ['./src/test/setup.ts'],
    restoreMocks: true,
  },
})
