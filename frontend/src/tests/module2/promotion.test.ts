import { describe, it, expect } from 'vitest'
import { apiRequest } from '../../api/http'
import { promotionToRequest } from '../../views/promociones'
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

describe('Módulo 2 - Alternar estado de promoción con body completo', () => {
  const promo: PromotionDto = {
    id: 1,
    name: 'Happy hour de bebidas',
    targetType: 'category',
    targetId: 7,
    discountType: 'percentage',
    discountValue: 15,
    startDate: '2026-01-01',
    endDate: '2026-12-31',
    timeStart: '17:00:00',
    timeEnd: '20:00:00',
    daysOfWeek: 'MON,TUE,WED,THU,FRI',
    isActive: true,
  }

  it('debería reconstruir TODOS los campos obligatorios que exige el servidor', () => {
    const request = promotionToRequest(promo, false)
    // El backend valida el body completo (@NotBlank/@NotNull) en el PUT:
    // cualquier campo ausente produciría un rechazo 400.
    expect(request.name).toBe('Happy hour de bebidas')
    expect(request.targetType).toBe('category')
    expect(request.targetId).toBe(7)
    expect(request.discountType).toBe('percentage')
    expect(request.discountValue).toBe(15)
    expect(request.startDate).toBe('2026-01-01')
    expect(request.endDate).toBe('2026-12-31')
    expect(request.timeStart).toBe('17:00:00')
    expect(request.timeEnd).toBe('20:00:00')
    expect(request.daysOfWeek).toBe('MON,TUE,WED,THU,FRI')
    expect(request.isActive).toBe(false)
    // Ningún campo obligatorio puede quedar sin definir.
    for (const field of [
      'name', 'targetType', 'targetId', 'discountType', 'discountValue',
      'startDate', 'endDate', 'timeStart', 'timeEnd', 'daysOfWeek', 'isActive',
    ] as const) {
      expect(request[field], `El campo ${field} debe estar presente`).not.toBeUndefined()
    }
  })

  it('debería invertir isActive al alternar y conservarlo si no se indica override', () => {
    const toggle = promotionToRequest(promo, !promo.isActive)
    expect(toggle.isActive).toBe(false)

    const sameState = promotionToRequest(promo)
    expect(sameState.isActive).toBe(true)
    expect(sameState.name).toBe(promo.name)
    expect(sameState.targetId).toBe(promo.targetId)
  })
})

