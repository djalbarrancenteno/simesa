import { listPromotions, activatePromotion, deactivatePromotion } from '../api/promotions';
import { el, renderEmpty, renderError, renderLoading, toast, errorMessage } from '../ui/dom';
import { upsertRecord, getAll, markSynced } from '../db/index';
import type { PromotionDto } from '../api/types';
import type { PromotionRecord } from '../db/index';

/** Configuración de promociones — CH-M02-05 (Could Have, RF-10). */
export async function renderPromociones(content: HTMLElement): Promise<void> {
  content.innerHTML = '';
  content.appendChild(el('h1', { class: 'page-title', text: 'Promociones' }));
  content.appendChild(
    el('p', { class: 'page-subtitle', text: 'Configuración de tarifas y promociones programadas por porcentaje o precio fijo con vigencia temporal.' }),
  );

  const region = el('div', { class: 'list-region' });
  const createBtn = el('button', { class: 'btn btn-primary', type: 'button', text: 'Nueva Promoción' });
  const toolbar = el('div', { class: 'toolbar' }, [createBtn]);
  content.append(toolbar, region);

  createBtn.addEventListener('click', () => {
    toast('Función de crear promoción disponible en la versión completa.', 'info');
  });

  // Cargar promociones desde API y sincronizar con IndexedDB
  async function loadAndRender(): Promise<void> {
    renderLoading(region, 'Cargando promociones…');
    listPromotions()
      .then((promotions) => {
        // Sincronizar con IndexedDB
        for (const prom of promotions) {
          upsertRecord<PromotionRecord>('promotions', {
            id: prom.id,
            name: prom.name,
            targetType: prom.targetType,
            targetId: prom.targetId,
            discountType: prom.discountType,
            discountValue: prom.discountValue,
            startDate: prom.startDate,
            endDate: prom.endDate,
            daysOfWeek: prom.daysOfWeek,
            timeStart: prom.timeStart,
            timeEnd: prom.timeEnd,
            isActive: prom.isActive,
            createdAt: Date.now(),
            updatedAt: Date.now(),
          } as PromotionRecord);
        }
        markSynced('promotions');
        renderRegionContent(region, promotions);
      })
      .catch((error) => {
        const msg = errorMessage(error);
        getAll<PromotionRecord>('promotions')
          .then((dbData) => {
            if (dbData.length > 0) {
              toast('Mostrando datos locales (modo offline).', 'info');
              renderRegionContent(region, dbData);
            } else {
              renderError(region, msg, () => void renderPromociones(content));
            }
          })
          .catch(() => renderError(region, msg, () => void renderPromociones(content)));
      });
  }

  loadAndRender();

  function renderRegionContent(region: HTMLElement, promotions: PromotionDto[]): void {
    region.innerHTML = '';
    if (promotions.length === 0) {
      renderEmpty(region, 'No hay promociones configuradas. Use "Nueva Promoción" para crear la primera.');
      return;
    }

    const table = el('table', { class: 'table' });
    const headRow = el('tr');
    for (const title of ['Nombre', 'Tipo', 'Descuento', 'Vigencia', 'Estado', 'Acciones']) {
      headRow.appendChild(el('th', { scope: 'col', text: title }));
    }
    table.appendChild(el('thead', {}, [headRow]));

    const body = el('tbody');
    for (const prom of promotions) {
      body.appendChild(buildPromotionRow(prom, region));
    }
    table.appendChild(body);

    region.appendChild(el('div', { class: 'table-wrap' }, [table]));
  }

  function buildPromotionRow(prom: PromotionDto, _region: HTMLElement): HTMLElement {
    const tr = el('tr');
    tr.appendChild(el('td', { text: prom.name }));
    tr.appendChild(el('td', { text: prom.targetType }));
    const discountText = prom.discountType === 'percentage' ? prom.discountValue + '%' : '$' + prom.discountValue.toFixed(2);
    tr.appendChild(el('td', { text: discountText }));
    const vigencia = prom.startDate + ' - ' + prom.endDate + ' (' + prom.daysOfWeek + ' ' + prom.timeStart + '-' + prom.timeEnd + ')';
    tr.appendChild(el('td', { text: vigencia }));

    const statusCell = el('td', {}, [
      el('span', {
        class: prom.isActive ? 'badge badge-ok' : 'badge badge-muted',
        text: prom.isActive ? 'Activa' : 'Inactiva',
      }),
    ]);
    tr.appendChild(statusCell);

    const actions = el('td', { class: 'cell-actions' });
    actions.appendChild(makeButton('Ver detalles', () => toast('Ver detalles', 'info')));
    const toggleLabel = prom.isActive ? 'Desactivar' : 'Activar';
    actions.appendChild(makeToggleButton(toggleLabel, prom.isActive, () => {
      // Llamar a API para activar/desactivar
      if (prom.isActive) {
        deactivatePromotion(prom.id).then(() => toast('Promoción desactivada', 'success')).catch(() => toast('Error al desactivar', 'error'));
      } else {
        activatePromotion(prom.id).then(() => toast('Promoción activada', 'success')).catch(() => toast('Error al activar', 'error'));
      }
    }));
    tr.appendChild(actions);
    return tr;
  }

  function makeButton(label: string, onClick: () => void): HTMLButtonElement {
    const btn = el('button', { class: 'btn btn-sm btn-ghost', type: 'button', text: label });
    btn.addEventListener('click', onClick);
    return btn;
  }

  function makeToggleButton(label: string, currentActive: boolean, onToggle: () => void): HTMLButtonElement {
    const variant = currentActive ? 'btn-danger' : 'btn-ok';
    const btn = el('button', { class: 'btn btn-sm ' + variant, type: 'button', text: label });
    btn.addEventListener('click', onToggle);
    return btn;
  }
}