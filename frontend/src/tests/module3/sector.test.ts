import { describe, expect, it } from 'vitest';
import { apiRequest } from '../../api/http';
import { createSector, deleteSector, getSector, listSectors, updateSector } from '../../api/sectors';
import { createTable } from '../../api/tables';
import type { SectorDto } from '../../api/types';

const suffix = (): string => `${Date.now()}-${Math.floor(Math.random() * 1_000_000)}`;

describe('Módulo 3 - CH-M03-01: Sectores del salón', () => {
  it('CH-M03-01a: debería crear un sector único', async () => {
    const name = `Sector-${suffix()}`;
    const sector = await createSector({ name });
    expect(sector.id).toBeGreaterThan(0);
    expect(sector.name).toBe(name);
    expect(sector.tablesCount).toBe(0);
  });

  it('CH-M03-01b: debería listar y obtener sectores', async () => {
    const name = `Sector-${suffix()}`;
    const created = await createSector({ name });
    const all = await listSectors();
    expect(all.some((s) => s.id === created.id && s.name === name)).toBe(true);
    const one = await getSector(created.id);
    expect(one.id).toBe(created.id);
    expect(one.name).toBe(name);
  });

  it('CH-M03-01c: debería actualizar un sector', async () => {
    const created = await createSector({ name: `Sector-${suffix()}` });
    const newName = `Sector Renombrado-${suffix()}`;
    const updated = await updateSector(created.id, { name: newName });
    expect(updated.id).toBe(created.id);
    expect(updated.name).toBe(newName);
  });

  it('CH-M03-01d: debería eliminar un sector sin mesas', async () => {
    const created = await createSector({ name: `Sector-${suffix()}` });
    await deleteSector(created.id);
    const all = await listSectors();
    expect(all.some((s) => s.id === created.id)).toBe(false);
  });

  it('CH-M03-01e: debería rechazar eliminar un sector con mesas (409)', async () => {
    const sector = await createSector({ name: `Sector-${suffix()}` });
    await createTable({ sectorId: sector.id, numberIdentifier: `M${suffix()}` });
    await expect(deleteSector(sector.id)).rejects.toMatchObject({ status: 409 });
  });

  it('CH-M03-01f: debería validar nombre vacío (400)', async () => {
    await expect(
      apiRequest<SectorDto>('/sectors', { method: 'POST', body: { name: '' } }),
    ).rejects.toMatchObject({ status: 400 });
  });
});
