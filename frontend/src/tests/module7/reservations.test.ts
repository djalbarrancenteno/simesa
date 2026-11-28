import { beforeAll, afterAll, describe, expect, it } from 'vitest';
import { ApiError } from '../../api/http';
import { getToken, setToken } from '../../auth/token';
import { createSector } from '../../api/sectors';
import { createTable, patchTableStatus } from '../../api/tables';
import { openOrder } from '../../api/orders';
import {
  cancelReservation,
  convertReservation,
  createReservation,
  getReservation,
  listReservations,
  updateReservation,
} from '../../api/reservations';
import { newClientUuid } from '../../sync/orders';
import type { OrderDto, ReservationDto, TableDto } from '../../api/types';

const suffix = (): string => `${Date.now()}-${Math.floor(Math.random() * 1_000_000)}`;

/** Sesión alternada por usuario (el setup global solo siembra admin). */
async function login(username: string, password: string): Promise<void> {
  const res = await fetch('http://localhost:8080/api/auth/login', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ username, password }),
  });
  if (!res.ok) throw new Error(`Login ${username} fallido: HTTP ${res.status}`);
  const data = (await res.json()) as { token: string };
  setToken(data.token);
}

/** Extrae el ApiError de una promesa que DEBE rechazar. */
async function expectApiError<T>(promise: Promise<T>): Promise<ApiError> {
  try {
    await promise;
  } catch (error) {
    if (error instanceof ApiError) return error;
    throw error;
  }
  throw new Error('Se esperaba un rechazo de la API');
}

/** Sector + mesa nuevos con sufijo único (aislamiento entre corridas). */
async function newTable(): Promise<TableDto> {
  const sector = await createSector({ name: `Sector-${suffix()}` });
  return createTable({ sectorId: sector.id, numberIdentifier: `M-${suffix()}` });
}

/** Reserva futura (2 h) sobre una mesa nueva con nombre de cliente único. */
async function newFutureReservation(tableId: number): Promise<ReservationDto> {
  return createReservation({
    tableId,
    clientName: `Cliente-${suffix()}`,
    clientPhone: `0412${Math.floor(Math.random() * 10_000_000)}`.slice(0, 11),
    reservationTime: new Date(Date.now() + 2 * 60 * 60 * 1000).toISOString(),
  });
}

describe('Módulo 7 - Reservas formales', () => {
  let createdId = 0;
  let createdTableId = 0;

  beforeAll(async () => {
    // El setup global ya loguea admin/admin123; se reloguea para asegurar token vivo.
    await login('admin', 'admin123');
  }, 30_000);

  afterAll(async () => {
    // Higiene: deja sesión admin para no contaminar otras suites.
    await login('admin', 'admin123');
  }, 30_000);

  it('listado y semillas: array no vacío, ACTIVE presente y orden ASC por reservationTime', async () => {
    const list = await listReservations();
    expect(Array.isArray(list)).toBe(true);
    expect(list.length).toBeGreaterThan(0);
    expect(list.some((r) => r.status === 'ACTIVE' && r.statusLabel === 'Activa')).toBe(true);
    for (let i = 1; i < list.length; i += 1) {
      const prev = new Date(list[i - 1].reservationTime).getTime();
      const curr = new Date(list[i].reservationTime).getTime();
      expect(curr).toBeGreaterThanOrEqual(prev);
    }
  }, 30_000);

  it('creación (201): reserva futura queda ACTIVE con etiqueta Activa y datos intactos', async () => {
    const table = await newTable();
    createdTableId = table.id;
    const reservation = await newFutureReservation(table.id);
    createdId = reservation.id;
    expect(reservation.id).toBeGreaterThan(0);
    expect(reservation.status).toBe('ACTIVE');
    expect(reservation.statusLabel).toBe('Activa');
    expect(reservation.clientName.startsWith('Cliente-')).toBe(true);
    expect(reservation.clientPhone).not.toBeNull();
    expect(reservation.tableId).toBe(table.id);
    expect(reservation.tableNumberIdentifier).toBe(table.numberIdentifier);
    expect(() => new Date(reservation.reservationTime).toISOString()).not.toThrow();
  }, 30_000);

  it('filtros combinables: status+from+to incluyen la reserva; tableId solo trae esa mesa; rango invertido → 400', async () => {
    const today = new Date().toISOString().slice(0, 10);
    const tomorrow = new Date(Date.now() + 24 * 3600e3).toISOString().slice(0, 10);
    const filtered = await listReservations({ status: 'ACTIVE', from: today, to: tomorrow });
    expect(filtered.some((r) => r.id === createdId)).toBe(true);
    const byTable = await listReservations({ tableId: createdTableId });
    expect(byTable.length).toBeGreaterThanOrEqual(1);
    for (const r of byTable) expect(r.tableId).toBe(createdTableId);
    const error = await expectApiError(listReservations({ from: '2030-01-02', to: '2030-01-01' }));
    expect(error.status).toBe(400);
    expect(error.message).toBe('El rango de fechas no es válido');
  }, 30_000);

  it('vigencia RN-R1: POST con fecha pasada → 400 "La fecha y hora de la reserva debe ser futura"', async () => {
    const table = await newTable();
    const error = await expectApiError(
      createReservation({
        tableId: table.id,
        clientName: `Pasado-${suffix()}`,
        reservationTime: new Date(Date.now() - 3600e3).toISOString(),
      }),
    );
    expect(error.status).toBe(400);
    expect(error.message).toBe('La fecha y hora de la reserva debe ser futura');
  }, 30_000);

  it('mesa ocupada RN-R2: comanda abierta en la mesa → POST reserva → 409', async () => {
    const table = await newTable();
    await openOrder({ clientUuid: newClientUuid(), tableId: table.id, dinersCount: 2 });
    const error = await expectApiError(
      createReservation({
        tableId: table.id,
        clientName: `Ocupada-${suffix()}`,
        reservationTime: new Date(Date.now() + 2 * 3600e3).toISOString(),
      }),
    );
    expect(error.status).toBe(409);
    expect(error.message).toBe('La mesa está ocupada: no se puede reservar');
  }, 30_000);

  it('edición PUT RN-R7: reserva ACTIVE refleja cambios de nombre, teléfono y hora', async () => {
    const updated = await updateReservation(createdId, {
      tableId: createdTableId,
      clientName: `Editado-${suffix()}`,
      clientPhone: `0414${Math.floor(Math.random() * 10_000_000)}`.slice(0, 11),
      reservationTime: new Date(Date.now() + 3 * 3600e3).toISOString(),
    });
    expect(updated.id).toBe(createdId);
    expect(updated.status).toBe('ACTIVE');
    expect(updated.clientName.startsWith('Editado-')).toBe(true);
    expect(updated.clientPhone).not.toBeNull();
    const time = new Date(updated.reservationTime).getTime();
    expect(time).toBeGreaterThan(Date.now() + 2 * 3600e3 - 60_000);
  }, 30_000);

  it('cancelación lógica RN-R5: DELETE → CANCELLED; segundo DELETE → 409', async () => {
    const table = await newTable();
    const reservation = await newFutureReservation(table.id);
    const cancelled = await cancelReservation(reservation.id);
    expect(cancelled.status).toBe('CANCELLED');
    expect(cancelled.statusLabel).toBe('Cancelada');
    const error = await expectApiError(cancelReservation(reservation.id));
    expect(error.status).toBe(409);
    expect(error.message).toBe('La reserva ya está cerrada');
  }, 30_000);

  it('conversión RN-R6: 201 con OrderDto OPEN; reserva FULFILLED; segunda conversión → 409', async () => {
    const table = await newTable();
    const reservation = await newFutureReservation(table.id);
    const order = (await convertReservation(reservation.id, {
      clientUuid: newClientUuid(),
      dinersCount: 2,
    })) as OrderDto;
    expect(order.id).toBeGreaterThan(0);
    expect(order.status).toBe('OPEN');
    expect(order.tableId).toBe(table.id);
    const fulfilled = await getReservation(reservation.id);
    expect(fulfilled.status).toBe('FULFILLED');
    expect(fulfilled.statusLabel).toBe('Cumplida');
    const error = await expectApiError(
      convertReservation(reservation.id, { clientUuid: newClientUuid(), dinersCount: 2 }),
    );
    expect(error.status).toBe(409);
  }, 30_000);

  it('conversión con mesa ocupada: comanda directa sobre mesa RESERVED → 409 al convertir la reserva', async () => {
    const table = await newTable();
    const reservation = await newFutureReservation(table.id);
    // La mesa quedó RESERVED tras crear la reserva; M3 permite abrir comanda
    // sobre mesa RESERVED. La mesa pasa a OCCUPIED y la conversión debe fallar.
    try {
      await openOrder({ clientUuid: newClientUuid(), tableId: table.id, dinersCount: 2 });
    } catch {
      // Comportamiento de respaldo: si el backend impide abrir comanda sobre
      // RESERVED, se fuerza AVAILABLE y se abre la comanda sobre mesa libre.
      await patchTableStatus(table.id, { status: 'AVAILABLE' });
      await openOrder({ clientUuid: newClientUuid(), tableId: table.id, dinersCount: 2 });
    }
    const error = await expectApiError(
      convertReservation(reservation.id, { clientUuid: newClientUuid(), dinersCount: 2 }),
    );
    expect(error.status).toBe(409);
    expect(error.message).toBe('La mesa está ocupada: no se puede convertir la reserva');
  }, 30_000);

  it('RBAC RN-R8: cajero SOLO LECTURA en reservas; crear/editar/cancelar/convertir → 403', async () => {
    // La reserva de prueba la crea admin (el cajero ya no puede crear reservas).
    const table = await newTable();
    const reservation = await newFutureReservation(table.id);
    await login('cajero', 'cajero123');
    try {
      // GET listado: lectura permitida (200) para el cajero.
      const list = await listReservations();
      expect(Array.isArray(list)).toBe(true);
      const byTable = await listReservations({ tableId: table.id });
      expect(byTable.some((r) => r.id === reservation.id)).toBe(true);

      // POST crear → 403 (antes era 201 con la matriz antigua).
      const createError = await expectApiError(
        createReservation({
          tableId: table.id,
          clientName: `Cajero-${suffix()}`,
          reservationTime: new Date(Date.now() + 2 * 3600e3).toISOString(),
        }),
      );
      expect(createError.status).toBe(403);

      // PUT editar → 403.
      const updateError = await expectApiError(
        updateReservation(reservation.id, {
          tableId: table.id,
          clientName: `Cajero-Editado-${suffix()}`,
          reservationTime: new Date(Date.now() + 3 * 3600e3).toISOString(),
        }),
      );
      expect(updateError.status).toBe(403);

      // DELETE cancelar → 403.
      const cancelError = await expectApiError(cancelReservation(reservation.id));
      expect(cancelError.status).toBe(403);

      // POST convertir a comanda → 403 (exclusivo de admin/waiter).
      const convertError = await expectApiError(
        convertReservation(reservation.id, { clientUuid: newClientUuid(), dinersCount: 2 }),
      );
      expect(convertError.status).toBe(403);
    } finally {
      await login('admin', 'admin123');
    }
  }, 30_000);

  it('token presente para todas las llamadas previas (sanidad del setup)', () => {
    expect(getToken()).not.toBeNull();
  }, 30_000);
});
