import { describe, it, expect, vi } from 'vitest'
import { apiRequest } from '../../api/http'
import type { PromotionDto, CreatePromotionRequest } from '../../api/types'

describe('Módulo 2 - CH-M02-05: Configuración de promociones', () => {
  it('CH-M02-05a: Debería listar promociones', async () => {
    const result = await apiRequest<PromotionDto[]>('/promotions', { method: 'GET' })
    expect(Array.isArray(result)).toBe(true)
  })

  it('CH-M02-05b: Debería crear una nueva promoción', async () => {
    const input: CreatePromotionRequest = {
      name: 'Descuento 10%',
      target_type: 'product',
      target_id: 1,
      discount_type: 'percentage',
      discount_value: 10,
      start_date: '2026-12-01',
      end_date: '2026-12-31',
      days_of_week: '1,2,3,4,5',
      time_start: '00:00',
      time_end: '23:59',
    }
    const created = await apiRequest<PromotionDto>('/promotions', {
      method: 'POST',
      body: input,
    })
    expect(created).not.toBeNull()
    expect(created.name).toBe('Descuento 10%')
    expect(created.discount_type).toBe('percentage')
    // Cleanup: desactivar promoción
    await apiRequest<PromotionDto>(`/promotions/${created.id}/desactivar`, {
      method: 'PUT',
    })
  })

  it('CH-M02-05c: Debería actualizar una promoción', async () => {
    // First create
    const created = await apiRequest<PromotionDto>('/promotions', {
      method: 'POST',
      body: {
        name: 'Promo Test',
        target_type: 'category',
        target_id: 1,
        discount_type: 'fixed_amount',
        discount_value: 50,
        start_date: '2026-11-01',
        end_date: '2026-11-30',
        days_of_week: '1,2,3,4,5',
        time_start: '00:00',
        time_end: '23:59',
      },
    })
    // Update
    const updated = await apiRequest<PromotionDto>(`/promotions/${created.id}`, {
      method: 'PUT',
      body: {
        name: 'Promo Test Actualizada',
        discount_value: 75,
      },
    })
    expect(updated.name).toBe('Promo Test Actualizada')
    expect(updated.discount_value).toBe(75)
    // Cleanup
    await apiRequest<PromotionDto>(`/promotions/${updated.id}/desactivar`, {
      method: 'PUT',
    })
  })
})