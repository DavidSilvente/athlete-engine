/// <reference types="vitest/config" />
import tailwindcss from '@tailwindcss/vite'
import react from '@vitejs/plugin-react'
import { defineConfig } from 'vite'

// Spring serves the build at /app/ from the jar (ADR 0009); Gradle packages build/spa.
export default defineConfig({
  base: '/app/',
  plugins: [react(), tailwindcss()],
  build: { outDir: 'build/spa', emptyOutDir: true },
  test: { environment: 'jsdom' },
})
