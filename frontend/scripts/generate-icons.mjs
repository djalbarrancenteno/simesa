/*
 * Genera los íconos PNG de la PWA SIMESA (CH-M01-01) sin dependencias externas:
 * solo `node:zlib` y escritura manual de chunks PNG (RGBA de 8 bits).
 *
 * Uso:  node scripts/generate-icons.mjs
 * Salida: public/icons/icon-180.png, icon-192.png, icon-512.png,
 *         icon-maskable-512.png
 *
 * Diseño: fondo teal a sangre completa (#0f766e) con la letra "S" blanca
 * construida a partir de una retícula de 5x7 celdas.
 */
import { mkdirSync, writeFileSync } from 'node:fs'
import { dirname, join } from 'node:path'
import { fileURLToPath } from 'node:url'
import { deflateSync } from 'node:zlib'

const __dirname = dirname(fileURLToPath(import.meta.url))
const outDir = join(__dirname, '..', 'public', 'icons')

const BACKGROUND = [15, 118, 110, 255] // #0f766e
const FOREGROUND = [255, 255, 255, 255]

// Retícula 5x7 de la letra "S".
const GLYPH = ['01111', '10000', '10000', '01110', '00001', '00001', '11110']

/* --------------------------- Codificación PNG --------------------------- */

const crcTable = (() => {
  const table = new Uint32Array(256)
  for (let n = 0; n < 256; n++) {
    let c = n
    for (let k = 0; k < 8; k++) c = c & 1 ? 0xedb88320 ^ (c >>> 1) : c >>> 1
    table[n] = c >>> 0
  }
  return table
})()

function crc32(buffer) {
  let crc = 0xffffffff
  for (const byte of buffer) crc = crcTable[(crc ^ byte) & 0xff] ^ (crc >>> 8)
  return (crc ^ 0xffffffff) >>> 0
}

function pngChunk(type, data) {
  const length = Buffer.alloc(4)
  length.writeUInt32BE(data.length, 0)
  const typeBuffer = Buffer.from(type, 'ascii')
  const crc = Buffer.alloc(4)
  crc.writeUInt32BE(crc32(Buffer.concat([typeBuffer, data])), 0)
  return Buffer.concat([length, typeBuffer, data, crc])
}

function encodePng(size, pixels) {
  const signature = Buffer.from([137, 80, 78, 71, 13, 10, 26, 10])
  const ihdr = Buffer.alloc(13)
  ihdr.writeUInt32BE(size, 0) // ancho
  ihdr.writeUInt32BE(size, 4) // alto
  ihdr[8] = 8 // bits por canal
  ihdr[9] = 6 // color RGBA
  const rowLength = size * 4
  const raw = Buffer.alloc((rowLength + 1) * size)
  for (let y = 0; y < size; y++) {
    const target = y * (rowLength + 1)
    raw[target] = 0 // filtro "None"
    Buffer.from(pixels.buffer, y * rowLength, rowLength).copy(raw, target + 1)
  }
  const idat = deflateSync(raw, { level: 9 })
  return Buffer.concat([
    signature,
    pngChunk('IHDR', ihdr),
    pngChunk('IDAT', idat),
    pngChunk('IEND', Buffer.alloc(0)),
  ])
}

/* ------------------------------ Dibujo --------------------------------- */

function fillRect(pixels, size, x, y, width, height, rgba) {
  for (let row = y; row < y + height; row++) {
    if (row < 0 || row >= size) continue
    for (let col = x; col < x + width; col++) {
      if (col < 0 || col >= size) continue
      const offset = (row * size + col) * 4
      pixels[offset] = rgba[0]
      pixels[offset + 1] = rgba[1]
      pixels[offset + 2] = rgba[2]
      pixels[offset + 3] = rgba[3]
    }
  }
}

/**
 * @param size lado del icono en px
 * @param glyphScale altura de la letra como fracción del lado (0..1)
 */
function renderIcon(size, glyphScale) {
  const pixels = new Uint8Array(size * size * 4)
  fillRect(pixels, size, 0, 0, size, size, BACKGROUND)
  const cell = Math.floor((size * glyphScale) / GLYPH.length)
  const glyphWidth = cell * GLYPH[0].length
  const glyphHeight = cell * GLYPH.length
  const x0 = Math.floor((size - glyphWidth) / 2)
  const y0 = Math.floor((size - glyphHeight) / 2)
  GLYPH.forEach((row, rowIndex) => {
    row.split('').forEach((bit, colIndex) => {
      if (bit === '1') {
        fillRect(pixels, size, x0 + colIndex * cell, y0 + rowIndex * cell, cell, cell, FOREGROUND)
      }
    })
  })
  return pixels
}

const targets = [
  { file: 'icon-180.png', size: 180, glyphScale: 0.62 },
  { file: 'icon-192.png', size: 192, glyphScale: 0.62 },
  { file: 'icon-512.png', size: 512, glyphScale: 0.62 },
  // Maskable: glifo más pequeño para respetar la zona segura del recorte Android.
  { file: 'icon-maskable-512.png', size: 512, glyphScale: 0.5 },
]

mkdirSync(outDir, { recursive: true })
for (const target of targets) {
  const path = join(outDir, target.file)
  writeFileSync(path, encodePng(target.size, renderIcon(target.size, target.glyphScale)))
  console.log(`Generado: ${path}`)
}
