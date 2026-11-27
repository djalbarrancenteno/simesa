import { describe, it, expect } from 'vitest'
import { apiRequest } from '../../api/http'
import type { SupplyDto } from '../../api/types'

describe('Módulo 2 - CH-M02-06: Administración de insumos', () => {
  it('CH-M02-06a: Debería listar insumos', async () => {
    const result = await apiRequest<SupplyDto[]>('/supplies', { method: 'GET' })
    expect(Array.isArray(result)).toBe(true)
  })

  it('CH-M02-06b: Debería crear un nuevo insumo', async () => {
    const created = await apiRequest<SupplyDto>('/supplies', {
      method: 'POST',
      body: {
        code: 'IN-' + Date.now(),
        name: 'Harina de trigo',
        unitBase: 'kg',
        unitPurchase: 'saco',
        conversionFactor: 25,
        unitCost: 1200,
        stockCurrent: 50,
        minStock: 10,
        isActive: true,
      },
    })
    expect(created.name).toBe('Harina de trigo')
    expect(created.conversionFactor).toBe(25)
  })

  it('CH-M02-06c: Debería actualizar un insumo', async () => {
    const code = 'IN-UPD-' + Date.now()
    const created = await apiRequest<SupplyDto>('/supplies', {
      method: 'POST',
      body: {
        code,
        name: 'Azúcar',
        unitBase: 'kg',
        unitPurchase: 'saco',
        conversionFactor: 50,
        unitCost: 900,
        stockCurrent: 40,
        minStock: 5,
        isActive: true,
      },
    })
    const updated = await apiRequest<SupplyDto>(`/supplies/${created.id}`, {
      method: 'PUT',
      body: {
        code,
        name: 'Azúcar refinada',
        unitBase: 'kg',
        unitPurchase: 'saco',
        conversionFactor: 50,
        unitCost: 950,
        minStock: 5,
        isActive: true,
      },
    })
    expect(updated.name).toBe('Azúcar refinada')
  })
})
