import { describe, it, expect, beforeEach, vi } from 'vitest'
import { apiRequest } from '../../api/http'
import type {
  ProductSimpleDto,
  CreateProductSimpleRequest,
} from '../api/types'

describe('Módulo 2 - CH-M02-02: Registro y gestión de productos simples', () => {
  beforeEach(() => {
    // cleanup logic optional
  })

  it('CH-M02-02a: Debería listar productos simples', async () => {
    const result = await apiRequest<ProductSimpleDto[]>('/products/simple', {
      method: 'GET',
    })
    expect(Array.isArray(result)).toBe(true)
  })

  it('CH-M02-02b: Debería crear un producto simple', async () => {
    const input: CreateProductSimpleRequest = {
      categoryId: 1,
      name: 'Coca Cola 600ml',
      description: 'Refresco de cola',
      basePrice: 3500,
      stockInitial: 50,
    }
    const created = await apiRequest<ProductSimpleDto>('/products/simple', {
      method: 'POST',
      body: input,
    })
    expect(created).not.toBeNull()
    expect(created.name).toBe('Coca Cola 600ml')
    expect(created.stockCurrent).toBe(50)
    // Cleanup: desactivar
    await apiRequest<ProductSimpleDto>(`/products/${created.id}`, {
      method: 'DELETE',
    })
  })

  it('CH-M02-02c: Debería modificar un producto simple', async () => {
    const created = await apiRequest<ProductSimpleDto>('/products/simple', {
      method: 'POST',
      body: {
        category_id: 1,
        name: 'Pizza Margherita',
        description: 'Pizza de queso y tomate',
        base_price: 8500,
        stock_initial: 20,
      },
    })
    const updated = await apiRequest<ProductSimpleDto>(`/products/${created.id}`, {
      method: 'PUT',
      body: {
        name: 'Pizza Margherita Special',
        description: 'Pizza especial de queso y tomate',
      },
    })
    expect(updated.name).toBe('Pizza Margherita Special')
    // Cleanup
    await apiRequest<ProductSimpleDto>(`/products/${updated.id}`, {
      method: 'DELETE',
    })
  })
})