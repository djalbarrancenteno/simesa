import fs from 'node:fs'
import path from 'node:path'
import { fileURLToPath } from 'node:url'
import { defineConfig } from 'vitest/config'
import type { ProxyOptions } from 'vite'

const __dirname = path.dirname(fileURLToPath(import.meta.url))
const certPath = path.resolve(__dirname, '.certs/localhost.pem')
const keyPath = path.resolve(__dirname, '.certs/localhost-key.pem')
const hasLocalCerts = fs.existsSync(certPath) && fs.existsSync(keyPath)

const httpsConfig = hasLocalCerts
  ? {
      cert: fs.readFileSync(certPath),
      key: fs.readFileSync(keyPath),
    }
  : undefined

const API_TARGET = 'http://localhost:8080'

const apiProxy: Record<string, ProxyOptions> = {
  '/api': {
    target: API_TARGET,
    changeOrigin: true,
  },
}

export default defineConfig({
  test: {
    setupFiles: ['./src/tests/setup.ts'],
    fileParallelism: false,
  },
  server: {
    host: '0.0.0.0',
    proxy: apiProxy,
    https: httpsConfig,
  },
  preview: {
    host: '0.0.0.0',
    proxy: apiProxy,
    https: httpsConfig,
  },
  build: {
    outDir: 'dist',
    emptyOutDir: true,
    assetsDir: 'assets',
    // Rutas relativas (./) para que el bundle funcione también servido desde el
    // backend Spring Boot (backend/src/main/resources/static) en la LAN.
    base: './',
  },
})