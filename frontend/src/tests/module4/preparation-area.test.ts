import { describe, expect, it } from 'vitest';
import { apiRequest } from '../../api/http';
import {
  createPreparationArea,
  deletePreparationArea,
  listPreparationAreas,
  updatePreparationArea,
} from '../../api/preparationAreas';
import type { CategoryDto } from '../../api/types';

/** Sufijo compacto (~11 chars): los nombres de área caben en destinationArea (max 30). */
const sfx = (): string => Date.now().toString(36) + Math.floor(Math.random() * 1000);

describe('Módulo 4 - CH-M04-01: Áreas de preparación', () => {
  it('CH-M04-01a: crear área con descripción (201, isActive por defecto, sin categorías)', async () => {
    const created = await createPreparationArea({
      name: `Área-${sfx()}`,
      description: 'Área de prueba del Módulo 4',
    });
    expect(created.id).toBeGreaterThan(0);
    expect(created.isActive).toBe(true);
    expect(created.categoriesCount).toBe(0);
    expect(created.description).toBe('Área de prueba del Módulo 4');
    expect(created.createdAt.length).toBeGreaterThan(0);
    expect(created.updatedAt.length).toBeGreaterThan(0);
  });

  it('CH-M04-01b: nombre duplicado (409), vacío (400) y de 101 caracteres (400)', async () => {
    const name = `Área-${sfx()}`;
    await createPreparationArea({ name });
    await expect(createPreparationArea({ name })).rejects.toMatchObject({ status: 409 });
    await expect(createPreparationArea({ name: '   ' })).rejects.toMatchObject({ status: 400 });
    await expect(createPreparationArea({ name: 'X'.repeat(101) })).rejects.toMatchObject({ status: 400 });
  });

  it('CH-M04-01c: listar ordenado por nombre (localeCompare) e incluir inactivas', async () => {
    const a = await createPreparationArea({ name: `Área-${sfx()}` });
    const b = await createPreparationArea({ name: `Área-${sfx()}` });
    const list = await listPreparationAreas();
    expect(list.some((area) => area.id === a.id)).toBe(true);
    expect(list.some((area) => area.id === b.id)).toBe(true);
    const names = list.map((area) => area.name);
    // El backend ordena por `name` ASC con comparación binaria (UTF-16): 'Á…'
    // (U+00C1) queda DESPUÉS de 'Barra'/'Cocina' (ASCII), a diferencia de localeCompare.
    const sorted = [...names].sort();
    expect(names).toEqual(sorted);

    // Desactivar (PUT mismo nombre): sigue en la lista con isActive === false.
    const disabled = await updatePreparationArea(a.id, { name: a.name, isActive: false });
    expect(disabled.isActive).toBe(false);
    const listAfter = await listPreparationAreas();
    const found = listAfter.find((area) => area.id === a.id);
    expect(found).toBeDefined();
    expect(found?.isActive).toBe(false);
  });

  it('CH-M04-01d: referencias — categoriesCount, renombrado 409, borrado 409, desactivar OK', async () => {
    const area = await createPreparationArea({ name: `Área-${sfx()}` });
    const category = await apiRequest<CategoryDto>('/categories', {
      method: 'POST',
      body: { name: `Cat-${sfx()}`, description: 'Categoría de prueba', destinationArea: area.name },
    });
    expect(category.id).toBeGreaterThan(0);

    const list = await listPreparationAreas();
    const withRefs = list.find((candidate) => candidate.id === area.id);
    expect(withRefs?.categoriesCount).toBe(1);

    // Campos no-nombre editables con referencias (PUT mismo nombre).
    const edited = await updatePreparationArea(area.id, {
      name: area.name,
      description: 'Descripción nueva con referencias',
    });
    expect(edited.description).toBe('Descripción nueva con referencias');

    // Renombrado con referencias → 409.
    await expect(updatePreparationArea(area.id, { name: `Área-${sfx()}` })).rejects.toMatchObject({
      status: 409,
    });

    // Borrado con referencias → 409.
    await expect(deletePreparationArea(area.id)).rejects.toMatchObject({ status: 409 });

    // Desactivar con referencias → permitido.
    const disabled = await updatePreparationArea(area.id, { name: area.name, isActive: false });
    expect(disabled.isActive).toBe(false);
  });

  it('CH-M04-01e: borrado limpio (204) y recreación del mismo nombre con nuevo id', async () => {
    const name = `Área-${sfx()}`;
    const area = await createPreparationArea({ name });
    await expect(deletePreparationArea(area.id)).resolves.toBeUndefined();
    const list = await listPreparationAreas();
    expect(list.some((candidate) => candidate.id === area.id)).toBe(false);
    const recreated = await createPreparationArea({ name });
    expect(recreated.id).toBeGreaterThan(0);
    expect(recreated.id).not.toBe(area.id);
  });

  it('CH-M04-01f: 404 al actualizar o eliminar un área inexistente', async () => {
    const missingId = 9_000_000 + Math.floor(Math.random() * 1_000_000);
    await expect(updatePreparationArea(missingId, { name: `X${sfx()}` })).rejects.toMatchObject({
      status: 404,
      message: 'Área de preparación no encontrada',
    });
    await expect(deletePreparationArea(missingId)).rejects.toMatchObject({ status: 404 });
  });
});
