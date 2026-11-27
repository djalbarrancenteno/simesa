import { describe, it, expect } from 'vitest'
import { apiRequest } from '../../api/http'
import type { CategoryDto, PromotionDto } from '../../api/types'

describe('Módulo 2 - CH-M02-05: Configuración de promociones', () => {
  it('CH-M02-05a: Debería listar promociones', async () => {
    const result = await apiRequest<PromotionDto[]>('/promotions', { method: 'GET' })
    expect(Array.isArray(result)).toBe(true)
  })

  it('CH-M02-05b: Debería crear una nueva promoción', async () => {
    const cat = await apiRequest<CategoryDto>('/categories', {
      method: 'POST',
      body: { name: 'CatPromo-' + Date.now(), description: 'Promo cat' },
    })
    const created = await apiRequest<PromotionDto>('/promotions', {
      method: 'POST',
      body: {
        name: 'Happy Hour ' + Date.now(),
        targetType: 'category',
        targetId: cat.id,
        discountType: 'percentage',
        discountValue: 15,
        startDate: '2026-01-01',
        endDate: '2026-12-31',
        daysOfWeek: 'MON,TUE,WED,THU,FRI',
        timeStart: '17:00:00',
        timeEnd: '20:00:00',
        isActive: true,
      },
    })
    expect(created.discountType).toBe('percentage')
    expect(created.discountValue).toBe(15)
  })

  it('CH-M02-05c: Debería actualizar una promoción', async () => {
    const cat = await apiRequest<CategoryDto>('/categories', {
      method: 'POST',
      body: { name: 'CatPromoUpd-' + Date.now(), description: 'Promo cat' },
    })
    const created = await apiRequest<PromotionDto>('/promotions', {
      method: 'POST',
      body: {
        name: 'Promo Inicial ' + Date.now(),
        targetType: 'category',
        targetId: cat.id,
        discountType: 'fixed_amount',
        discountValue: 50,
        startDate: '2026-01-01',
        endDate: '2026-12-31',
        daysOfWeek: 'SAT,SUN',
        timeStart: '12:00:00',
        timeEnd: '16:00:00',
        isActive: true,
      },
    })
    const updated = await apiRequest<PromotionDto>(`/promotions/${created.id}`, {
      method: 'PUT',
      body: {
        name: 'Promo Actualizada ' + Date.now(),
        targetType: 'category',
        targetId: cat.id,
        discountType: 'fixed_amount',
        discountValue: 75,
        startDate: '2026-01-01',
        endDate: '2026-12-31',
        daysOfWeek: 'SAT,SUN',
        timeStart: '12:00:00',
        timeEnd: '18:00:00',
        isActive: true,
      },
    })
    expect(updated.discountValue).toBe(75)
  })
})
