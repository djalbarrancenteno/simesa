import { errorMessage, isOffline } from '../api/http';
import { createSector, deleteSector, listSectors, updateSector } from '../api/sectors';
import { listReservations } from '../api/reservations';
import { createTable, listTables, patchTableStatus } from '../api/tables';
import { TABLE_STATUSES } from '../api/types';
import type { ReservationDto, SectorDto, TableDto, TableRequest, TableStatus } from '../api/types';
import { getCurrentUser } from '../auth/session';
import { getAll, listPendingSyncOrders, markSynced, upsertRecord } from '../db';
import type { DiningTableRecord, SectorRecord } from '../db';
import { flushSyncQueue } from '../sync/orders';
import { openReservationConvertDialog } from './reservas';
import { confirmDialog, openDialog } from '../ui/dialog';
import { el, noticeBanner, renderError, renderLoading, selectField, textField, toast } from '../ui/dom';
import { mountReadyNotifications } from './kdsNotifications';

/** Etiquetas en español de los estados de mesa (solo presentación; espejo de TableStatus.java). */
const TABLE_STATUS_LABELS: Record<TableStatus, string> = {
  AVAILABLE: 'Disponible',
  RESERVED: 'Reservada',
  OCCUPIED: 'Ocupada',
  TO_BILL: 'Por cobrar',
};

/** Salón: sectores, mapa de mesas, estado operativo y cola de sincronización (RF-11, RF-12, CH-M03-01/02/08). */
export async function renderSalon(content: HTMLElement): Promise<void> {
  content.innerHTML = '';
  content.appendChild(el('h1', { class: 'page-title', text: 'Salón — Sectores y Mesas' }));
  content.appendChild(
    el('p', { class: 'page-subtitle', text: 'Mapa de mesas por sector, cambio de estado operativo y acceso a comandas.' }),
  );

  const user = getCurrentUser();
  const isAdmin = user?.role === 'admin';
  const canPatchStatus = user?.role === 'admin' || user?.role === 'waiter';

  /** Reservas ACTIVE por mesa (Módulo 7): alimenta el botón "Sentar reserva" del salón. */
  const activeReservations = new Map<number, ReservationDto>();

  let sectorsCache: SectorDto[] = [];
  let currentSectorFilter = '';
  let currentStatusFilter = '';

  const syncBar = el('div', { class: 'toolbar' });
  const filterBar = el('div', { class: 'toolbar' });
  const sectorsRegion = el('div', { class: 'list-region' });
  const tablesRegion = el('div', { class: 'list-region' });
  const readyRegion = el('div', { class: 'ready-region' });
  content.append(syncBar, readyRegion, sectorsRegion, filterBar, tablesRegion);

  const sectorFilterSelect = el('select', { class: 'input', 'aria-label': 'Filtrar por sector' });
  const statusFilterSelect = el('select', { class: 'input', 'aria-label': 'Filtrar por estado' });
  sectorFilterSelect.appendChild(el('option', { value: '', text: 'Sector: todos' }));
  for (const status of TABLE_STATUSES) {
    statusFilterSelect.appendChild(el('option', { value: status, text: TABLE_STATUS_LABELS[status] }));
  }
  filterBar.append(sectorFilterSelect, statusFilterSelect);
  sectorFilterSelect.addEventListener('change', () => {
    currentSectorFilter = sectorFilterSelect.value;
    void loadTables();
  });
  statusFilterSelect.addEventListener('change', () => {
    currentStatusFilter = statusFilterSelect.value;
    void loadTables();
  });

  /* ------------------------------ Barra de sincronización ------------------------------ */

  function renderSyncBar(): void {
    syncBar.innerHTML = '';
    void listPendingSyncOrders()
      .then((pending) => {
        if (pending.length === 0) return;
        syncBar.appendChild(noticeBanner('warn', `${pending.length} comanda(s) offline pendiente(s) de sincronización.`));
        const btn = el('button', { class: 'btn btn-primary', type: 'button', text: 'Sincronizar ahora' });
        btn.addEventListener('click', () => {
          btn.disabled = true;
          void flushSyncQueue()
            .then((summary) => {
              if (summary.applied.length > 0) {
                toast(`${summary.applied.length} comanda(s) sincronizada(s).`, 'success');
              }
              for (const conflict of summary.conflicts) {
                toast(`Conflicto (${conflict.type}): ${conflict.message}`, 'error');
              }
              if (summary.stockAlerts.length > 0) {
                toast(`Alertas de stock generadas: ${summary.stockAlerts.length}.`, 'info');
              }
            })
            .catch((error: unknown) => toast(errorMessage(error), 'error'))
            .finally(() => {
              btn.disabled = false;
              renderSyncBar();
              void loadTables();
            });
        });
        syncBar.appendChild(btn);
      })
      .catch(() => {
        /* IndexedDB no disponible: sin cola local. */
      });
  }

  /* ------------------------------ Sectores ------------------------------ */

  async function loadSectors(): Promise<void> {
    renderLoading(sectorsRegion, 'Cargando sectores…');
    try {
      const sectors = await listSectors();
      for (const sector of sectors) {
        void upsertRecord('sectors', {
          id: sector.id,
          name: sector.name,
          tablesCount: sector.tablesCount,
        }).catch(() => undefined);
      }
      void markSynced('sectors').catch(() => undefined);
      sectorsCache = sectors;
      refreshSectorFilterOptions();
      renderSectors(sectors);
    } catch (error) {
      if (isOffline(error)) {
        const mirrored = await getAll<SectorRecord>('sectors').catch(() => [] as SectorRecord[]);
        if (mirrored.length > 0) {
          sectorsCache = mirrored.map((r) => ({
            id: r.id,
            name: r.name,
            tablesCount: r.tablesCount,
            createdAt: '',
            updatedAt: '',
          }));
          refreshSectorFilterOptions();
          renderSectors(
            sectorsCache,
            'Sin conexión: mostrando sectores guardados localmente.',
          );
          return;
        }
      }
      renderError(sectorsRegion, errorMessage(error), () => void loadSectors());
    }
  }

  function refreshSectorFilterOptions(): void {
    const selected = sectorFilterSelect.value;
    sectorFilterSelect.innerHTML = '';
    sectorFilterSelect.appendChild(el('option', { value: '', text: 'Sector: todos' }));
    for (const sector of sectorsCache) {
      sectorFilterSelect.appendChild(el('option', { value: String(sector.id), text: sector.name }));
    }
    sectorFilterSelect.value = selected;
  }

  function renderSectors(sectors: SectorDto[], offlineNotice?: string): void {
    sectorsRegion.innerHTML = '';
    sectorsRegion.appendChild(el('h2', { class: 'page-title', text: 'Sectores' }));
    if (offlineNotice) sectorsRegion.appendChild(noticeBanner('warn', offlineNotice));
    if (isAdmin) {
      const newBtn = el('button', { class: 'btn btn-primary', type: 'button', text: 'Nuevo sector' });
      newBtn.addEventListener('click', () => openSectorForm());
      sectorsRegion.appendChild(newBtn);
    }
    if (sectors.length === 0) {
      sectorsRegion.appendChild(el('p', { class: 'state-text', text: 'No hay sectores registrados.' }));
      return;
    }
    const titles = ['Sector', 'Mesas'];
    if (isAdmin) titles.push('Acciones');
    const table = el('table', { class: 'table' });
    const head = el('tr');
    for (const title of titles) head.appendChild(el('th', { scope: 'col', text: title }));
    table.appendChild(el('thead', {}, [head]));
    const body = el('tbody');
    for (const sector of sectors) body.appendChild(buildSectorRow(sector));
    table.appendChild(body);
    sectorsRegion.appendChild(el('div', { class: 'table-wrap' }, [table]));
  }

  function buildSectorRow(sector: SectorDto): HTMLElement {
    const tr = el('tr');
    tr.appendChild(el('td', { text: sector.name }));
    tr.appendChild(el('td', { text: String(sector.tablesCount) }));
    if (isAdmin) {
      const actions = el('td', { class: 'cell-actions' });
      const editBtn = el('button', { class: 'btn btn-sm btn-ghost', type: 'button', text: 'Editar' });
      editBtn.addEventListener('click', () => openSectorForm(sector));
      const delBtn = el('button', { class: 'btn btn-sm btn-danger', type: 'button', text: 'Eliminar' });
      delBtn.addEventListener('click', () => {
        void confirmDialog({
          title: 'Eliminar sector',
          message: `¿Eliminar "${sector.name}"? No es posible si tiene mesas asociadas.`,
          danger: true,
          confirmLabel: 'Eliminar',
        })
          .then((ok) => {
            if (!ok) return undefined;
            return deleteSector(sector.id).then(() => {
              toast('Sector eliminado.', 'success');
              void loadSectors();
              void loadTables();
            });
          })
          .catch((error: unknown) => toast(errorMessage(error), 'error'));
      });
      actions.append(editBtn, delBtn);
      tr.appendChild(actions);
    }
    return tr;
  }

  function openSectorForm(sector?: SectorDto): void {
    const handle = openDialog(sector ? 'Editar sector' : 'Nuevo sector');
    const nameField = textField('Nombre del sector', { value: sector?.name ?? '', maxlength: 100 });
    handle.body.appendChild(nameField.wrap);
    const cancelBtn = el('button', { class: 'btn btn-ghost', type: 'button', text: 'Cancelar' });
    const saveBtn = el('button', { class: 'btn btn-primary', type: 'button', text: 'Guardar' });
    handle.footer.append(cancelBtn, saveBtn);
    cancelBtn.addEventListener('click', () => handle.close());
    saveBtn.addEventListener('click', () => {
      const name = nameField.input.value.trim();
      if (name.length === 0) {
        nameField.setError('El nombre del sector es obligatorio.');
        return;
      }
      saveBtn.disabled = true;
      const action = sector ? updateSector(sector.id, { name }) : createSector({ name });
      void action
        .then(() => {
          handle.close();
          toast(sector ? 'Sector actualizado.' : 'Sector creado.', 'success');
          void loadSectors();
          void loadTables();
        })
        .catch((error: unknown) => {
          saveBtn.disabled = false;
          toast(errorMessage(error), 'error');
        });
    });
  }

  /* ------------------------------ Mesas ------------------------------ */

  async function loadTables(): Promise<void> {
    renderLoading(tablesRegion, 'Cargando mesas…');
    const sectorFilter = currentSectorFilter !== '' ? Number(currentSectorFilter) : undefined;
    const statusFilter = currentStatusFilter !== '' ? (currentStatusFilter as TableStatus) : undefined;
    try {
      const tables = await listTables({ sectorId: sectorFilter, status: statusFilter });
      for (const tableDto of tables) {
        void upsertRecord('tables', {
          id: tableDto.id,
          sectorId: tableDto.sectorId,
          sectorName: tableDto.sectorName,
          numberIdentifier: tableDto.numberIdentifier,
          capacity: tableDto.capacity,
          status: tableDto.status,
          statusLabel: tableDto.statusLabel,
          isActive: tableDto.isActive,
          activeOrderId: tableDto.activeOrderId,
        }).catch(() => undefined);
      }
      void markSynced('tables').catch(() => undefined);
      // Módulo 7: si hay mesas RESERVED, se resuelven sus reservas ACTIVE para
      // el botón "Sentar reserva". Un fallo de M7 no rompe el salón.
      activeReservations.clear();
      if (tables.some((t) => t.status === 'RESERVED')) {
        try {
          const actives = await listReservations({ status: 'ACTIVE' });
          for (const r of actives) {
            if (r.tableId !== null) activeReservations.set(r.tableId, r);
          }
        } catch {
          /* M7 no disponible: el salón sigue funcionando. */
        }
      }
      renderTables(tables);
    } catch (error) {
      if (isOffline(error)) {
        const mirrored = await getAll<DiningTableRecord>('tables').catch(() => [] as DiningTableRecord[]);
        if (mirrored.length > 0) {
          const filtered = mirrored.filter(
            (r) =>
              (sectorFilter === undefined || r.sectorId === sectorFilter) &&
              (statusFilter === undefined || r.status === statusFilter),
          );
          renderTables(
            filtered.map((r) => ({
              id: r.id,
              sectorId: r.sectorId,
              sectorName: r.sectorName,
              numberIdentifier: r.numberIdentifier,
              capacity: r.capacity,
              status: r.status,
              statusLabel: r.statusLabel,
              isActive: r.isActive,
              activeOrderId: r.activeOrderId,
              createdAt: '',
              updatedAt: '',
            })),
            'Sin conexión: mostrando mesas guardadas localmente.',
          );
          return;
        }
      }
      renderError(tablesRegion, errorMessage(error), () => void loadTables());
    }
  }

  function renderTables(tables: TableDto[], offlineNotice?: string): void {
    tablesRegion.innerHTML = '';
    tablesRegion.appendChild(el('h2', { class: 'page-title', text: 'Mesas' }));
    if (offlineNotice) tablesRegion.appendChild(noticeBanner('warn', offlineNotice));
    if (isAdmin) {
      const newTableBtn = el('button', { class: 'btn btn-primary', type: 'button', text: 'Nueva mesa' });
      newTableBtn.addEventListener('click', () => openTableForm());
      tablesRegion.appendChild(newTableBtn);
    }
    if (tables.length === 0) {
      tablesRegion.appendChild(el('p', { class: 'state-text', text: 'No hay mesas que coincidan con el filtro.' }));
      return;
    }
    const titles = ['Mesa', 'Sector', 'Capacidad', 'Estado', 'Comanda', 'Reserva'];
    if (canPatchStatus) titles.push('Cambiar estado');
    const table = el('table', { class: 'table' });
    const head = el('tr');
    for (const title of titles) head.appendChild(el('th', { scope: 'col', text: title }));
    table.appendChild(el('thead', {}, [head]));
    const body = el('tbody');
    for (const t of tables) body.appendChild(buildTableRow(t));
    table.appendChild(body);
    tablesRegion.appendChild(el('div', { class: 'table-wrap' }, [table]));
  }

  function buildTableRow(t: TableDto): HTMLElement {
    const tr = el('tr');
    tr.appendChild(el('td', { text: t.numberIdentifier }));
    tr.appendChild(el('td', { text: t.sectorName }));
    tr.appendChild(el('td', { text: String(t.capacity) }));
    const badge = t.isActive
      ? el('span', { class: 'badge badge-ok', text: t.statusLabel })
      : el('span', { class: 'badge badge-muted', text: 'Inactiva' });
    tr.appendChild(el('td', {}, [badge]));
    const comandaCell = el('td', { class: 'cell-actions' });
    const openBtn = el('button', {
      class: 'btn btn-sm btn-primary',
      type: 'button',
      text: t.activeOrderId !== null ? 'Ver comanda' : 'Abrir comanda',
    });
    openBtn.addEventListener('click', () => {
      window.location.hash = `#/comanda/${t.id}`;
    });
    comandaCell.appendChild(openBtn);
    tr.appendChild(comandaCell);
    // Módulo 7: columna Reserva. Solo en mesas RESERVED hay acción de reserva.
    const reservaCell = el('td', { class: 'cell-actions' });
    if (t.status === 'RESERVED') {
      const reservation = activeReservations.get(t.id);
      const reserveBtn = el('button', {
        class: 'btn btn-sm btn-ghost',
        type: 'button',
        text: reservation !== undefined ? 'Sentar reserva' : 'Ver reservas',
      });
      reserveBtn.addEventListener('click', () => {
        if (reservation !== undefined) {
          openReservationConvertDialog(reservation, () => { void loadTables(); });
        } else {
          window.location.hash = '#/reservas';
        }
      });
      reservaCell.appendChild(reserveBtn);
      tr.appendChild(reservaCell);
    } else {
      tr.appendChild(el('td', { text: '' }));
    }
    if (canPatchStatus) {
      const statusCell = el('td');
      const select = el('select', { class: 'input', 'aria-label': `Estado de la mesa ${t.numberIdentifier}` });
      for (const status of TABLE_STATUSES) {
        const opt = el('option', { value: status, text: TABLE_STATUS_LABELS[status] });
        if (status === t.status) opt.selected = true;
        select.appendChild(opt);
      }
      const applyBtn = el('button', { class: 'btn btn-sm btn-ghost', type: 'button', text: 'Aplicar' });
      applyBtn.addEventListener('click', () => {
        void patchTableStatus(t.id, { status: select.value as TableStatus })
          .then(() => {
            toast('Estado de mesa actualizado.', 'success');
            void loadTables();
          })
          .catch((error: unknown) => toast(errorMessage(error), 'error'));
      });
      statusCell.append(select, applyBtn);
      tr.appendChild(statusCell);
    }
    return tr;
  }

  function openTableForm(): void {
    if (sectorsCache.length === 0) {
      toast('Primero registre al menos un sector.', 'info');
      return;
    }
    const handle = openDialog('Nueva mesa');
    const sectorField = selectField('Sector', sectorsCache.map((s) => ({ value: String(s.id), label: s.name })));
    const numberField = textField('Identificador de la mesa (número)', { placeholder: 'Ej. M12', maxlength: 30 });
    const capacityField = textField('Capacidad', { type: 'number', value: '4' });
    handle.body.append(sectorField.wrap, numberField.wrap, capacityField.wrap);
    const cancelBtn = el('button', { class: 'btn btn-ghost', type: 'button', text: 'Cancelar' });
    const saveBtn = el('button', { class: 'btn btn-primary', type: 'button', text: 'Guardar' });
    handle.footer.append(cancelBtn, saveBtn);
    cancelBtn.addEventListener('click', () => handle.close());
    saveBtn.addEventListener('click', () => {
      const sectorId = Number(sectorField.input.value);
      const numberIdentifier = numberField.input.value.trim();
      const capacityRaw = capacityField.input.value.trim();
      const capacity = Number(capacityRaw);
      let hasError = false;
      if (!Number.isInteger(sectorId) || sectorId <= 0) {
        sectorField.setError('Seleccione un sector válido.');
        hasError = true;
      } else {
        sectorField.setError(null);
      }
      if (numberIdentifier.length === 0) {
        numberField.setError('El identificador es obligatorio.');
        hasError = true;
      } else {
        numberField.setError(null);
      }
      const capacityValue = capacityRaw !== '' && Number.isFinite(capacity) && capacity >= 1
        ? Math.floor(capacity)
        : undefined;
      if (capacityRaw !== '' && capacityValue === undefined) {
        capacityField.setError('La capacidad debe ser mayor o igual a 1.');
        hasError = true;
      } else {
        capacityField.setError(null);
      }
      if (hasError) return;
      const request: TableRequest = { sectorId, numberIdentifier };
      if (capacityValue !== undefined) request.capacity = capacityValue;
      saveBtn.disabled = true;
      void createTable(request)
        .then(() => {
          handle.close();
          toast('Mesa creada.', 'success');
          void loadSectors();
          void loadTables();
        })
        .catch((error: unknown) => {
          saveBtn.disabled = false;
          toast(errorMessage(error), 'error');
        });
    });
  }

  renderSyncBar();
  void loadSectors();
  void loadTables();
  mountReadyNotifications(readyRegion);
}
