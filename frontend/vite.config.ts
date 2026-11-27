import { defineConfig } from 'vitest/config'
import type { ProxyOptions } from 'vite'

/**
 * Configuracion de desarrollo y build de la PWA SIMESA (MÃ³dulo 1, CH-M01-01).
 *
 * RNF-07 â€” HTTPS / TLS 1.3:
 *   En desarrollo el servidor de Vite sirve la aplicaciÃ³n en `localhost`
 *   (contexto seguro permitido para Service Workers y almacenamiento).
 *   EN PRODUCCIÃ“N la aplicaciÃ³n DEBE servirse Ãºnicamente detrÃ¡s de un
 *   proxy/reverse proxy que termine TLS 1.3 (HTTPS), porque:
 *     1. Los Service Workers solo se registran en contextos seguros
 *        (HTTPS o localhost).
 *     2. El token JWT viaja en cabecera `Authorization` y no debe
 *       transitar en claro.
 *   El detalle de despliegue (certificados, carga balanceada, dominio)
 *   lo documentarÃ¡ el supervisor en la fase de puesta en producciÃ³n.
 */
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
    // M5: las suites de caja comparten la fila única de system_config y los
    // turnos del backend real; se ejecutan en secuencia para evitar carreras.
    fileParallelism: false,
  },
  server: {
    host: '0.0.0.0',
    proxy: apiProxy,
    https: true,
  },
  preview: {
    proxy: apiProxy,
  },
  build: {
    outDir: 'dist',
    emptyOutDir: true,
    // `public/sw.js` y `public/manifest.webmanifest` se copian tal cual a la
    // raÃ­z de `dist/`, por lo que quedan servidos en `/sw.js` y
    // `/manifest.webmanifest` (requisito de instalabilidad de la PWA).
    assetsDir: 'assets',
  },
})
