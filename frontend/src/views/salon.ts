import { errorMessage, isOffline } from '../api/http';
import { listReservations } from '../api/reservations';
import { listTables } from '../api/tables';
import { TABLE_STATUSES } from '../api/types';
import type { ReservationDto, SectorDto, TableDto, TableStatus } from '../api/types';
import { listSectors } from '../api/sectors';
import { getCurrentUser } from '../auth/session';
import { getAll, listPendingSyncOrders, upsertRecord } from '../db';
import type { DiningTableRecord, SectorRecord } from '../db';
import { flushSyncQueue } from '../sync/orders';
import { openReservationConvertDialog, renderReservas } from './reservas';
import { renderComanda } from './comanda';
import { mountReadyNotifications } from './kdsNotifications';
import { tabStrip } from '../ui/tabs';
import { el, noticeBanner, renderError, renderEmpty, renderLoading, toast } from '../ui/dom';

/** Etiquetas en español de los estados de mesa (solo presentación). */
const TABLE_STATUS_LABELS: Record<TableStatus, string> = {
  AVAILABLE: 'Disponible',
  RESERVED: 'Reservada',
  OCCUPIED: 'Ocupada',
  TO_BILL: 'Por cobrar',
};

/**
 * Área de Atención: pestañas «Mesas» y «Reservas» con filtros rápidos de
 * sector/piso, estado y buscador. El mapa de mesas es una cuadrícula táctil
 * con código de color por estado; al elegir una mesa, la comanda se abre en
 * el panel de detalle (vista dividida en tablet/escritorio y hoja deslizante
 * en móvil). El cajero consulta el salón en modo solo lectura.
 */
export async function renderSalon(content: HTMLElement, params: string[]): Promise<void> {
  const user = getCurrentUser();
  const isCashier = user?.role === 'cashier';
  /** Mesonero y administrador atienden mesas; el cajero solo consulta. */
  const canServe = user?.role === 'admin' || user?.role === 'waiter';

  content.innerHTML = '';
  content.appendChild(
    el('div', { class: 'page-head' }, [
      el('h1', { class: 'page-title', text: isCashier ? 'Salón — consulta' : 'Atención al salón' }),
      el('p', {
        class: 'page-subtitle',
        text: isCashier
          ? 'Estado de mesas y reservas en tiempo real.'
          : 'Mapa de mesas, toma de comandas y reservas del día.',
      }),
    ]),
  );

  const tabs = tabStrip(
    [
      { key: 'mesas', label: 'Mesas' },
      { key: 'reservas', label: 'Reservas' },
    ],
    params[0] === 'reservas' ? 'reservas' : 'mesas',
    (key) => {
      const target = key === 'reservas' ? '#/salon/reservas' : '#/salon';
      if (window.location.hash !== target) {
        window.location.hash = target;
      } else {
        showTab(key);
      }
    },
  );
  content.appendChild(tabs.element);

  const tabHost = el('div');
  content.appendChild(tabHost);
  let currentTab = params[0] === 'reservas' ? 'reservas' : 'mesas';

  function showTab(key: string): void {
    currentTab = key;
    tabs.setActive(key);
    tabHost.innerHTML = '';
    if (key === 'reservas') {
      void renderReservas(tabHost);
    } else {
      renderMesasTab();
    }
  }

  /* ------------------------------- Pestaña Mesas ------------------------- */

  function renderMesasTab(): void {
    /** Reservas activas por mesa: alimenta el botón «Sentar reserva». */
    const activeReservations = new Map<number, ReservationDto>();
    let sectorsCache: SectorDto[] = [];
    let currentSectorFilter = '';
    let currentStatusFilter = '';
    let currentSearch = '';

    const syncBar = el('div', { class: 'list-region' });
    const readyRegion = el('div', { class: 'ready-region' });
    const filterBar = el('div', { class: 'filter-bar' });
    const gridRegion = el('div', { class: 'list-region' });
    const detailPane = el('div', { class: 'split-detail', hidden: '' });
    const splitView = el('div', { class: 'split-view' }, [
      el('div', {}, [gridRegion]),
      detailPane,
    ]);
    tabHost.append(syncBar, readyRegion, filterBar, splitView);

    /* ---------------------- Filtros rápidos de mesas ---------------------- */
    const sectorFilterSelect = el('select', { class: 'input', 'aria-label': 'Filtrar por sector' });
    const statusFilterSelect = el('select', { class: 'input', 'aria-label': 'Filtrar por estado' });
    const searchInput = el('input', {
      class: 'input',
      type: 'search',
      'aria-label': 'Buscar mesa',
      placeholder: 'Buscar mesa…',
    });
    sectorFilterSelect.appendChild(el('option', { value: '', text: 'Sector: todos' }));
    for (const status of TABLE_STATUSES) {
      statusFilterSelect.appendChild(el('option', { value: status, text: TABLE_STATUS_LABELS[status] }));
    }
    statusFilterSelect.appendChild(el('option', { value: '', text: 'Estado: todos' }));
    // Mueve «Estado: todos» al principio y déjalo seleccionado por defecto.
    statusFilterSelect.insertBefore(statusFilterSelect.lastChild as Node, statusFilterSelect.firstChild);
    statusFilterSelect.value = '';
    filterBar.append(sectorFilterSelect, statusFilterSelect, searchInput);
    sectorFilterSelect.addEventListener('change', () => {
      currentSectorFilter = sectorFilterSelect.value;
      void loadTables();
    });
    statusFilterSelect.addEventListener('change', () => {
      currentStatusFilter = statusFilterSelect.value;
      void loadTables();
    });
    searchInput.addEventListener('input', () => {
      currentSearch = searchInput.value.trim().toLowerCase();
      void loadTables();
    });

    /* ------------------- Barra de sincronización offline ------------------ */

    function renderSyncBar(): void {
      syncBar.innerHTML = '';
      void listPendingSyncOrders()
        .then((pending) => {
          if (pending.length === 0) return;
          syncBar.appendChild(
            noticeBanner('warn', `${pending.length} comanda(s) capturada(s) sin conexión esperando sincronizar.`),
          );
          const btn = el('button', { class: 'btn btn-primary', type: 'button', text: 'Sincronizar ahora' });
          btn.addEventListener('click', () => {
            btn.disabled = true;
            void flushSyncQueue()
              .then((summary) => {
                if (summary.applied.length > 0) {
                  toast(`${summary.applied.length} comanda(s) sincronizada(s).`, 'success');
                }
                for (const conflict of summary.conflicts) {
                  toast(`Conflicto: ${conflict.message}`, 'error');
                }
                if (summary.stockAlerts.length > 0) {
                  const detalle = summary.stockAlerts
                    .map((alert) => `${alert.productName}: se necesita ${alert.required} y hay ${alert.available}`)
                    .join(' · ');
                  toast(`Quiebre de stock tras sincronizar: ${detalle}`, 'error');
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
          /* Sin base local disponible: no hay cola que mostrar. */
        });
    }

    /* ------------------------------ Carga de datos ------------------------ */

    async function loadSectors(): Promise<void> {
      try {
        const sectors = await listSectors();
        for (const sector of sectors) {
          void upsertRecord('sectors', {
            id: sector.id,
            name: sector.name,
            tablesCount: sector.tablesCount,
          }).catch(() => undefined);
        }
        sectorsCache = sectors;
        refreshSectorFilterOptions();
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
            return;
          }
        }
        /* Sin sectores alcanzables: el filtro queda en «todos». */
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

    async function loadTables(): Promise<void> {
      renderLoading(gridRegion, 'Cargando mesas…');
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
        // Reservas activas para las mesas reservadas (botón «Sentar reserva»).
        activeReservations.clear();
        if (tables.some((t) => t.status === 'RESERVED')) {
          try {
            const actives = await listReservations({ status: 'ACTIVE' });
            for (const r of actives) {
              if (r.tableId !== null) activeReservations.set(r.tableId, r);
            }
          } catch {
            /* Las reservas no bloquean el mapa de mesas. */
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
              'Sin conexión: mostrando las mesas guardadas localmente.',
            );
            return;
          }
        }
        renderError(gridRegion, errorMessage(error), () => void loadTables());
      }
    }

    /* ------------------------------ Cuadrícula ----------------------------- */

    function renderTables(tables: TableDto[], offlineNotice?: string): void {
      gridRegion.innerHTML = '';
      if (offlineNotice) gridRegion.appendChild(noticeBanner('warn', offlineNotice));

      const filtered = currentSearch.length > 0
        ? tables.filter(
            (t) =>
              t.numberIdentifier.toLowerCase().includes(currentSearch) ||
              t.sectorName.toLowerCase().includes(currentSearch),
          )
        : tables;

      if (filtered.length === 0) {
        renderEmpty(gridRegion, 'No hay mesas que coincidan con el filtro.');
        return;
      }

      const grid = el('div', { class: 'table-grid' });
      for (const table of filtered) grid.appendChild(buildTableCard(table));
      gridRegion.appendChild(grid);
    }

    function buildTableCard(table: TableDto): HTMLElement {
      const card = el('button', {
        class: 'table-card',
        type: 'button',
        'data-status': table.status,
        'aria-label': `Mesa ${table.numberIdentifier}, ${table.statusLabel}`,
      });
      if (!table.isActive) card.classList.add('is-inactive');

      const statusBadge = el('span', { class: 'badge table-status-badge', text: table.statusLabel });
      statusBadge.style.background = statusBadgeBackground(table.status);
      statusBadge.style.color = '#fff';

      card.appendChild(
        el('div', { class: 'table-card-top' }, [
          el('span', { class: 'table-number', text: table.numberIdentifier }),
          el('span', { class: 'table-capacity', text: `${table.capacity} puestos` }),
        ]),
      );
      card.appendChild(statusBadge);

      const meta = el('div', { class: 'table-meta' });
      meta.appendChild(el('span', { text: table.sectorName }));
      if (table.activeOrderId !== null && table.isActive) {
        meta.appendChild(el('span', { text: `Comanda #${table.activeOrderId}` }));
      }
      if (table.status === 'RESERVED') {
        const reservation = activeReservations.get(table.id);
        if (reservation) {
          meta.appendChild(el('span', { text: `Reserva de ${reservation.clientName}` }));
        } else {
          meta.appendChild(el('span', { text: 'Reservada para próxima hora' }));
        }
      }
      if (!table.isActive) {
        meta.appendChild(el('span', { text: 'Mesa fuera de servicio' }));
      }
      card.appendChild(meta);

      card.addEventListener('click', () => {
        if (!table.isActive) {
          toast('Esta mesa está fuera de servicio.', 'info');
          return;
        }
        if (isCashier) {
          // El cajero consulta: sin apertura de comandas ni cambio de estado.
          if (table.activeOrderId !== null) {
            toast(`La mesa ${table.numberIdentifier} tiene la comanda #${table.activeOrderId}.`, 'info');
          } else {
            toast(`Mesa ${table.numberIdentifier}: ${table.statusLabel}.`, 'info');
          }
          return;
        }
        if (table.status === 'RESERVED') {
          const reservation = activeReservations.get(table.id);
          if (reservation !== undefined && canServe) {
            openReservationConvertDialog(reservation, () => {
              void loadTables();
            });
            return;
          }
        }
        if (!canServe) return;
        openDetailPane(table);
      });

      return card;
    }

    function statusBadgeBackground(status: TableStatus): string {
      switch (status) {
        case 'AVAILABLE':
          return '#35c26b';
        case 'RESERVED':
          return '#4da6ff';
        case 'OCCUPIED':
          return '#ffb020';
        case 'TO_BILL':
          return '#ff7f11';
        default:
          return '#78828c';
      }
    }

    /* ---------------------- Panel de detalle (comanda) -------------------- */

    function openDetailPane(table: TableDto): void {
      splitView.classList.add('has-detail');
      detailPane.hidden = false;
      detailPane.innerHTML = '';
      const head = el('div', { class: 'sheet-close-row' });
      const closeBtn = el('button', {
        class: 'btn btn-ghost btn-sm',
        type: 'button',
        text: 'Cerrar',
        title: 'Cerrar el detalle',
      });
      closeBtn.addEventListener('click', closeDetailPane);
      head.appendChild(closeBtn);
      detailPane.appendChild(head);
      const comandaHost = el('div');
      detailPane.appendChild(comandaHost);
      void renderComanda(comandaHost, [String(table.id)], {
        embedded: true,
        onClosePanel: closeDetailPane,
      });
    }

    function closeDetailPane(): void {
      detailPane.hidden = true;
      detailPane.innerHTML = '';
      splitView.classList.remove('has-detail');
      void loadTables();
    }

    renderSyncBar();
    void loadSectors();
    void loadTables();
    mountReadyNotifications(readyRegion);
  }

  showTab(currentTab);
}
