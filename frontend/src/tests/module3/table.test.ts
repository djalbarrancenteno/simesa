import { describe, expect, it } from 'vitest';
import { apiRequest } from '../../api/http';
import { createSector } from '../../api/sectors';
import {
  createTable,
  deleteTable,
  getTable,
  listTables,
  patchTableStatus,
  updateTable,
} from '../../api/tables';
import type { SectorDto, TableDto } from '../../api/types';

const suffix = (): string => `${Date.now()}-${Math.floor(Math.random() * 1_000_000)}`;

async function newSector(): Promise<SectorDto> {
  return createSector({ name: `Sector-${suffix()}` });
}

describe('Módulo 3 - CH-M03-02: Mesas del salón', () => {
  it('CH-M03-02a: debería crear una mesa con defaults operativos', async () => {
    const sector = await newSector();
    const numberIdentifier = `M-${suffix()}`;
    const table = await createTable({ sectorId: sector.id, numberIdentifier });
    expect(table.id).toBeGreaterThan(0);
    expect(table.numberIdentifier).toBe(numberIdentifier);
    expect(table.sectorId).toBe(sector.id);
    expect(table.capacity).toBe(4);
    expect(table.status).toBe('AVAILABLE');
    expect(table.statusLabel).toBe('Disponible');
    expect(table.isActive).toBe(true);
    expect(table.activeOrderId).toBeNull();
  });

  it('CH-M03-02b: debería listar mesas filtradas por sector, estado y actividad', async () => {
    const sector = await newSector();
    const created = await createTable({ sectorId: sector.id, numberIdentifier: `M-${suffix()}` });
    const bySector = await listTables({ sectorId: sector.id });
    expect(bySector.some((t) => t.id === created.id)).toBe(true);
    const bySectorStatus = await listTables({ sectorId: sector.id, status: 'AVAILABLE' });
    expect(bySectorStatus.some((t) => t.id === created.id)).toBe(true);
    const byInactive = await listTables({ sectorId: sector.id, isActive: false });
    expect(byInactive.some((t) => t.id === created.id)).toBe(false);
  });

  it('CH-M03-02c: debería obtener una mesa por id', async () => {
    const sector = await newSector();
    const created = await createTable({ sectorId: sector.id, numberIdentifier: `M-${suffix()}` });
    const one = await getTable(created.id);
    expect(one.id).toBe(created.id);
    expect(one.sectorName).toBe(sector.name);
  });

  it('CH-M03-02d: debería cambiar el estado operativo con PATCH', async () => {
    const sector = await newSector();
    const created = await createTable({ sectorId: sector.id, numberIdentifier: `M-${suffix()}` });
    const patched = await patchTableStatus(created.id, { status: 'RESERVED' });
    expect(patched.status).toBe('RESERVED');
    expect(patched.statusLabel).toBe('Reservada');
    const restored = await patchTableStatus(created.id, { status: 'AVAILABLE' });
    expect(restored.status).toBe('AVAILABLE');
  });

  it('CH-M03-02e: debería actualizar la capacidad de una mesa', async () => {
    const sector = await newSector();
    const created = await createTable({ sectorId: sector.id, numberIdentifier: `M-${suffix()}` });
    const updated = await updateTable(created.id, {
      sectorId: sector.id,
      numberIdentifier: created.numberIdentifier,
      capacity: 6,
    });
    expect(updated.capacity).toBe(6);
  });

  it('CH-M03-02f: debería aplicar soft delete (isActive=false)', async () => {
    const sector = await newSector();
    const created = await createTable({ sectorId: sector.id, numberIdentifier: `M-${suffix()}` });
    await deleteTable(created.id);
    const after = await getTable(created.id);
    expect(after.isActive).toBe(false);
    const inactive = await listTables({ sectorId: sector.id, isActive: false });
    expect(inactive.some((t) => t.id === created.id)).toBe(true);
  });

  it('CH-M03-02g: debería rechazar un estado de mesa inválido (400)', async () => {
    const sector = await newSector();
    const created = await createTable({ sectorId: sector.id, numberIdentifier: `M-${suffix()}` });
    await expect(
      apiRequest<TableDto>(`/tables/${created.id}/status`, {
        method: 'PATCH',
        body: { status: ' LIBRE ' },
      }),
    ).rejects.toMatchObject({ status: 400 });
  });
});
