import { describe, it, expect, vi } from 'vitest'
import { apiRequest } from '../../api/http'
import type { ProductSimpleDto } from '../../api/types'

describe('Módulo 2 - CH-M02-04: Indicador visual dinámico cuando producto está agotado o le faltan insumos', () => {
  it('CH-M02-04a: Debería listar productos simples con su stock actual', async () => {
    const result = await apiRequest<ProductSimpleDto[]>('/products/simple', {
      method: 'GET',
    })
    expect(Array.isArray(result)).toBe(true)
    // Verificar que los productos tengan stock_current definido
    result.forEach((prod) => {
      expect(prod.stockCurrent).not.toBeUndefined()
      expect(typeof prod.stockCurrent).toBe('number')
    })
  })

  it('CH-M02-04b: Debería listar productos disponibles (param disponible=true)', async () => {
    const result = await apiRequest<ProductSimpleDto[]>('/products/simple', {
      method: 'GET',
      params: { available: 'true' },
    })
    expect(Array.isArray(result)).toBe(true)
    // Todos los productos devueltos deberían tener stock suficiente
    result.forEach((prod) => {
      expect(prod.stockCurrent).toBeGreaterThan(0)
    })
  })

  it('CH-M02-04c: Debería listar productos no disponibles (param disponible=false)', async () => {
    const result = await apiRequest<ProductSimpleDto[]>('/products/simple', {
      method: 'GET',
      params: { available: 'false' },
    })
    expect(Array.isArray(result)).toBe(true)
    // Los productos pueden tener stock 0 o estar inactivos
    result.forEach((prod) => {
      expect(prod.isActive).toBe(true) // aún estarían activos pero sin stock
    })
  })
})