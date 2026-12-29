/// <reference types="vitest/config" />
import tailwindcss from '@tailwindcss/vite'
import react from '@vitejs/plugin-react'
import { fileURLToPath } from 'node:url'
import { defineConfig } from 'vite'

// The Host header is kept, so the redirects around sign-in stay on the dev server.
const backend = { target: 'http://localhost:8080', changeOrigin: false }

// Spring serves the build at /app/ from the jar (ADR 0009); Gradle packages build/spa.
export default defineConfig({
  base: '/app/',
  plugins: [react(), tailwindcss()],
  resolve: { alias: { '@': fileURLToPath(new URL('./src', import.meta.url)) } },
  server: { proxy: { '/api': backend, '/login': backend, '/logout': backend } },
  build: { outDir: 'build/spa', emptyOutDir: true },
  test: { environment: 'jsdom', setupFiles: './src/test/setup.ts' },
})
