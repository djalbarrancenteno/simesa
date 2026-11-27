import { describe, it, expect } from 'vitest'
import { apiRequest } from '../../api/http'
import type { InventoryAdjustmentDto, SupplyDto } from '../../api/types'

describe('Módulo 2 - CH-M02-10: Ajustes manuales de inventario y registro de mermas', () => {
  it('CH-M02-10a: Debería listar ajustes de inventario', async () => {
    const result = await apiRequest<InventoryAdjustmentDto[]>('/inventory-adjustments', { method: 'GET' })
    expect(Array.isArray(result)).toBe(true)
  })

  it('CH-M02-10b: Debería crear un ajuste de inventario positivo', async () => {
    const supply = await apiRequest<SupplyDto>('/supplies', {
      method: 'POST',
      body: {
        code: 'IN-ADJ-' + Date.now(),
        name: 'Insumo Ajuste',
        unitBase: 'und',
        unitPurchase: 'caja',
        conversionFactor: 1,
        unitCost: 100,
        stockCurrent: 20,
        minStock: 5,
        isActive: true,
      },
    })
    const created = await apiRequest<InventoryAdjustmentDto>('/inventory-adjustments', {
      method: 'POST',
      body: {
        supplyId: supply.id,
        userId: 1,
        adjustmentType: 'positive',
        quantity: 50,
        reason: 'Conteo Físico',
      },
    })
    expect(created.adjustmentType).toBe('positive')
    expect(created.quantity).toBe(50)
    expect(created.reason).toBe('Conteo Físico')
  })

  it('CH-M02-10c: Debería crear un ajuste de inventario negativo (merma)', async () => {
    const supply = await apiRequest<SupplyDto>('/supplies', {
      method: 'POST',
      body: {
        code: 'IN-MER-' + Date.now(),
        name: 'Insumo Merma',
        unitBase: 'und',
        unitPurchase: 'caja',
        conversionFactor: 1,
        unitCost: 100,
        stockCurrent: 50,
        minStock: 5,
        isActive: true,
      },
    })
    const created = await apiRequest<InventoryAdjustmentDto>('/inventory-adjustments', {
      method: 'POST',
      body: {
        supplyId: supply.id,
        userId: 1,
        adjustmentType: 'negative',
        quantity: 20,
        reason: 'Rotura',
      },
    })
    expect(created.adjustmentType).toBe('negative')
    expect(created.quantity).toBe(20)
    expect(created.reason).toBe('Rotura')
  })
})
