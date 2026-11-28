import { errorMessage } from '../api/http';
import { listReservations, createReservation, updateReservation, cancelReservation, convertReservation } from '../api/reservations';
import { listTables } from '../api/tables';
import { RESERVATION_STATUSES } from '../api/types';
import type { ConvertReservationRequest, OrderDto, ReservationDto, ReservationRequest, ReservationStatus, TableDto } from '../api/types';
import { getCurrentUser } from '../auth/session';
import { newClientUuid } from '../sync/orders';
import { confirmDialog, openDialog } from '../ui/dialog';
import { el, formatUtc, renderError, renderLoading, selectField, textField, toast } from '../ui/dom';

/** Etiquetas en español de los estados de reserva (solo presentación; espejo de statusLabel del backend). */
const STATUS_LABELS: Record<ReservationStatus, string> = {
  ACTIVE: 'Activa',
  FULFILLED: 'Cumplida',
  CANCELLED: 'Cancelada',
};

/** Clases de badge por estado de reserva (clases existentes en style.css). */
const STATUS_BADGE: Record<ReservationStatus, string> = {
  ACTIVE: 'badge badge-ok',
  FULFILLED: 'badge badge-muted',
  CANCELLED: 'badge badge-warn',
};

/**
 * Libro de reservas del día: creación, edición, cancelación y conversión a
 * comanda al sentar al cliente. El listado se refresca periódicamente; la
 * liberación automática de reservas vencidas la resuelve el servidor y este
 * panel nunca la simula localmente. El cajero accede en modo consulta.
 */
export async function renderReservas(content: HTMLElement, options: { embedded?: boolean } = {}): Promise<void> {
  content.innerHTML = '';
  if (!options.embedded) {
    content.appendChild(el('h1', { class: 'page-title', text: 'Reservas' }));
    content.appendChild(
      el('p', { class: 'page-subtitle', text: 'Reservas del salón: alta, edición, cancelación y sentado de clientes.' }),
    );
  }

  const user = getCurrentUser();
  // El cajero solo consulta el libro de reservas; la escritura es de sala y
  // administración (el servidor rechaza al cajero con «acceso denegado»).
  const canWrite = user?.role === 'admin' || user?.role === 'waiter';
  const canConvert = user?.role === 'admin' || user?.role === 'waiter';

  /* ------------------------------ Barras superiores ------------------------------ */

  const toolbar = el('div', { class: 'toolbar toolbar-start' });
  if (canWrite) {
    const newBtn = el('button', { class: 'btn btn-primary', type: 'button', text: 'Nueva reserva' });
    newBtn.addEventListener('click', () => openReservationForm());
    toolbar.appendChild(newBtn);
  } else {
    toolbar.appendChild(
      el('span', { class: 'badge badge-muted', text: 'Modo consulta: la gestión de reservas corresponde a sala' }),
    );
  }
  content.appendChild(toolbar);

  const filterBar = el('div', { class: 'toolbar' });
  const statusFilter = el('select', { class: 'input', 'aria-label': 'Filtrar por estado' });
  statusFilter.appendChild(el('option', { value: '', text: 'Estado: todas' }));
  for (const status of RESERVATION_STATUSES) {
    statusFilter.appendChild(el('option', { value: status, text: STATUS_LABELS[status] }));
  }
  const fromInput = el('input', { class: 'input', type: 'date', 'aria-label': 'Fecha desde' });
  const toInput = el('input', { class: 'input', type: 'date', 'aria-label': 'Fecha hasta' });
  statusFilter.addEventListener('change', () => void loadReservations());
  fromInput.addEventListener('change', () => void loadReservations());
  toInput.addEventListener('change', () => void loadReservations());
  filterBar.append(statusFilter, fromInput, toInput);
  content.appendChild(filterBar);

  const region = el('div', { class: 'list-region' });
  content.appendChild(region);

  /* ------------------------------ Listado ------------------------------ */

  async function loadReservations(): Promise<void> {
    renderLoading(region, 'Cargando reservas…');
    const status = statusFilter.value !== '' ? (statusFilter.value as ReservationStatus) : undefined;
    const from = fromInput.value !== '' ? fromInput.value : undefined;
    const to = toInput.value !== '' ? toInput.value : undefined;
    try {
      const reservas = await listReservations({ status, from, to });
      renderReservations(reservas);
    } catch (error) {
      renderError(region, errorMessage(error), () => void loadReservations());
    }
  }

  function renderReservations(reservas: ReservationDto[]): void {
    region.innerHTML = '';
    region.appendChild(el('h2', { class: 'section-title', text: 'Reservas del libro' }));
    if (reservas.length === 0) {
      region.appendChild(el('p', { class: 'state-text', text: 'No hay reservas que coincidan con el filtro.' }));
      return;
    }
    const titles = ['Mesa', 'Cliente', 'Teléfono', 'Fecha y hora', 'Estado', 'Acciones'];
    const table = el('table', { class: 'table' });
    const head = el('tr');
    for (const title of titles) head.appendChild(el('th', { scope: 'col', text: title }));
    table.appendChild(el('thead', {}, [head]));
    const body = el('tbody');
    for (const r of reservas) body.appendChild(buildReservationRow(r));
    table.appendChild(body);
    region.appendChild(el('div', { class: 'table-wrap' }, [table]));
  }

  function buildReservationRow(r: ReservationDto): HTMLElement {
    const tr = el('tr');
    tr.appendChild(el('td', { text: r.tableNumberIdentifier ?? '—' }));
    tr.appendChild(el('td', { text: r.clientName }));
    tr.appendChild(el('td', { text: r.clientPhone ?? '—' }));
    tr.appendChild(el('td', { text: formatUtc(r.reservationTime) }));
    const badge = el('span', { class: STATUS_BADGE[r.status], text: r.statusLabel });
    tr.appendChild(el('td', {}, [badge]));
    if (r.status !== 'ACTIVE') {
      tr.appendChild(el('td', { text: '—' }));
      return tr;
    }
    const actions = el('td', { class: 'cell-actions' });
    if (canWrite) {
      const editBtn = el('button', { class: 'btn btn-sm btn-ghost', type: 'button', text: 'Editar' });
      editBtn.addEventListener('click', () => openReservationForm(r));
      const cancelBtn = el('button', { class: 'btn btn-sm btn-danger', type: 'button', text: 'Cancelar' });
      cancelBtn.addEventListener('click', () => {
        void confirmDialog({
          title: 'Cancelar reserva',
          message: `¿Cancelar la reserva de "${r.clientName}" en la mesa ${r.tableNumberIdentifier ?? r.tableId}?`,
          danger: true,
          confirmLabel: 'Cancelar reserva',
        })
          .then((ok) => {
            if (!ok) return undefined;
            return cancelReservation(r.id).then(() => {
              toast('Reserva cancelada.', 'success');
              void loadReservations();
            });
          })
          .catch((error: unknown) => toast(errorMessage(error), 'error'));
      });
      actions.append(editBtn, cancelBtn);
    }
    if (canConvert) {
      const seatBtn = el('button', { class: 'btn btn-sm btn-primary', type: 'button', text: 'Sentar cliente' });
      seatBtn.addEventListener('click', () => openReservationConvertDialog(r, () => { void loadReservations(); }));
      actions.appendChild(seatBtn);
    }
    tr.appendChild(actions.childElementCount > 0 ? actions : el('td', { text: '—' }));
    return tr;
  }

  /* ------------------------------ Formulario crear/editar ------------------------------ */

  function openReservationForm(reservation?: ReservationDto): void {
    void listTables({ isActive: true })
      .then((tables) => {
        const isReservable = (t: TableDto): boolean => t.status === 'AVAILABLE' || t.status === 'RESERVED';
        let eligible = tables.filter(isReservable);
        if (reservation) {
          // En edición, la mesa actual SIEMPRE va en la lista (aunque esté
          // ocupada): el PUT re-evalúa su estado en el servidor.
          const current = tables.find((t) => t.id === reservation.tableId);
          if (current && !eligible.some((t) => t.id === current.id)) eligible = [current, ...eligible];
        }
        if (eligible.length === 0) {
          toast('No hay mesas disponibles para reservar.', 'info');
          return;
        }
        const handle = openDialog(reservation ? 'Editar reserva' : 'Nueva reserva');
        const options = eligible.map((t) => ({
          value: String(t.id),
          label: `${t.numberIdentifier} — ${t.sectorName} (${t.statusLabel})`,
        }));
        const tableField = selectField('Mesa', options, reservation ? String(reservation.tableId) : undefined);
        const nameField = textField('Nombre del cliente', { value: reservation?.clientName ?? '', maxlength: 150 });
        const phoneField = textField('Teléfono de contacto', { value: reservation?.clientPhone ?? '', maxlength: 30 });
        const dateField = textField('Fecha y hora', {
          type: 'datetime-local',
          value: toDatetimeLocalValue(
            reservation ? new Date(reservation.reservationTime) : new Date(Date.now() + 2 * 60 * 60 * 1000),
          ),
        });
        handle.body.append(tableField.wrap, nameField.wrap, phoneField.wrap, dateField.wrap);
        const cancelBtn = el('button', { class: 'btn btn-ghost', type: 'button', text: 'Cancelar' });
        const saveBtn = el('button', { class: 'btn btn-primary', type: 'button', text: 'Guardar' });
        handle.footer.append(cancelBtn, saveBtn);
        cancelBtn.addEventListener('click', () => handle.close());
        saveBtn.addEventListener('click', () => {
          const clientName = nameField.input.value.trim();
          const clientPhone = phoneField.input.value.trim();
          const rawTime = dateField.input.value;
          const tableId = Number(tableField.input.value);
          const time = new Date(rawTime);
          let hasError = false;
          if (clientName.length === 0) {
            nameField.setError('El nombre del cliente es obligatorio.');
            hasError = true;
          } else {
            nameField.setError(null);
          }
          if (!Number.isInteger(tableId) || tableId <= 0) {
            tableField.setError('Seleccione una mesa válida.');
            hasError = true;
          } else {
            tableField.setError(null);
          }
          if (rawTime === '' || Number.isNaN(time.getTime())) {
            dateField.setError('Indique una fecha y hora válidas.');
            hasError = true;
          } else {
            dateField.setError(null);
          }
          if (hasError) return;
          const request: ReservationRequest = {
            tableId,
            clientName,
            // toISOString() produce ISO-8601 con zona (UTC): cumple RN-R1/§10.1.
            reservationTime: time.toISOString(),
          };
          if (clientPhone.length > 0) request.clientPhone = clientPhone;
          saveBtn.disabled = true;
          const action = reservation ? updateReservation(reservation.id, request) : createReservation(request);
          void action
            .then(() => {
              handle.close();
              toast(reservation ? 'Reserva actualizada.' : 'Reserva creada.', 'success');
              void loadReservations();
            })
            .catch((error: unknown) => {
              saveBtn.disabled = false;
              toast(errorMessage(error), 'error');
            });
        });
      })
      .catch((error: unknown) => toast(errorMessage(error), 'error'));
  }

  /* ------------------------------ Polling LAN (§10.2.3) ------------------------------ */

  const poll = window.setInterval(() => {
    if (!document.body.contains(region)) {
      window.clearInterval(poll);
      return;
    }
    void loadReservations();
  }, 30000);

  void loadReservations();
}

/** Convierte una fecha al valor `YYYY-MM-DDTHH:mm` con componentes LOCALES para `datetime-local`. */
function toDatetimeLocalValue(date: Date): string {
  const pad = (n: number): string => String(n).padStart(2, '0');
  return (
    `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}` +
    `T${pad(date.getHours())}:${pad(date.getMinutes())}`
  );
}

/**
 * Diálogo de conversión reserva → comanda («sentar cliente»). Lo usa el libro
 * de reservas y también el mapa de mesas (mesas reservadas). Al confirmar se
 * abre la comanda; la mesa pasa a ocupada y la reserva queda cumplida en el
 * servidor.
 */
export function openReservationConvertDialog(reservation: ReservationDto, onDone?: (order: OrderDto) => void): void {
  const handle = openDialog(`Sentar cliente — Mesa ${reservation.tableNumberIdentifier ?? reservation.tableId}`);
  const dinersField = textField('Comensales', { type: 'number', value: '2' });
  const nameField = textField('Nombre del cliente', { value: reservation.clientName, maxlength: 150 });
  const taxIdField = textField('Cédula / RIF', { maxlength: 30 });
  handle.body.append(dinersField.wrap, nameField.wrap, taxIdField.wrap);
  const cancelBtn = el('button', { class: 'btn btn-ghost', type: 'button', text: 'Cancelar' });
  const saveBtn = el('button', { class: 'btn btn-primary', type: 'button', text: 'Sentar cliente' });
  handle.footer.append(cancelBtn, saveBtn);
  cancelBtn.addEventListener('click', () => handle.close());
  saveBtn.addEventListener('click', () => {
    const dinersRaw = dinersField.input.value.trim();
    const dinersCount = Number(dinersRaw);
    let hasError = false;
    if (dinersRaw === '' || !Number.isInteger(dinersCount) || dinersCount < 1) {
      dinersField.setError('La cantidad de comensales debe ser un entero mayor o igual a 1.');
      hasError = true;
    } else {
      dinersField.setError(null);
    }
    if (hasError) return;
    const request: ConvertReservationRequest = { clientUuid: newClientUuid(), dinersCount };
    const clientName = nameField.input.value.trim();
    if (clientName.length > 0) request.clientName = clientName;
    const clientTaxId = taxIdField.input.value.trim();
    if (clientTaxId.length > 0) request.clientTaxId = clientTaxId;
    saveBtn.disabled = true;
    void convertReservation(reservation.id, request)
      .then((order) => {
        handle.close();
        toast('Reserva convertida en comanda. Mesa ocupada.', 'success');
        onDone?.(order);
      })
      .catch((error: unknown) => {
        saveBtn.disabled = false;
        toast(errorMessage(error), 'error');
      });
  });
}
