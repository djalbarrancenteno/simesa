import { describe, it, expect, vi } from 'vitest'
import { apiRequest } from '../../api/http'
import type { InventoryAdjustmentDto } from '../../api/types'

describe('Módulo 2 - CH-M02-10: Ajustes manuales de inventario y registro de mermas', () => {
  it('CH-M02-10a: Debería listar ajustes de inventario', async () => {
    const result = await apiRequest<InventoryAdjustmentDto[]>('/inventory-adjustments', {
      method: 'GET',
    })
    expect(Array.isArray(result)).toBe(true)
  })

  it('CH-M02-10b: Debería crear un ajuste de inventario positivo', async () => {
    const input = {
      supply_id: 1,
      adjustment_type: 'positive',
      quantity: 50,
      reason: 'Conteo Físico',
    }
    const created = await apiRequest<InventoryAdjustmentDto>('/inventory-adjustments', {
      method: 'POST',
      body: input,
    })
    expect(created).not.toBeNull()
    expect(created.adjustment_type).toBe('positive')
    expect(created.quantity).toBe(50)
    expect(created.reason).toBe('Conteo Físico')
    // Cleanup not required for audit trail
  })

  it('CH-M02-10c: Debería crear un ajuste de inventario negativo (merma)', async () => {
    const input = {
      supply_id: 1,
      adjustment_type: 'negative',
      quantity: 20,
      reason: 'Rotura',
    }
    const created = await apiRequest<InventoryAdjustmentDto>('/inventory-adjustments', {
      method: 'POST',
      body: input,
    })
    expect(created).not.toBeNull()
    expect(created.adjustment_type).toBe('negative')
    expect(created.quantity).toBe(20)
    expect(created.reason).toBe('Rotura')
  })
})