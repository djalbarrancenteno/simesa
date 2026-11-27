/**
 * Componente de indicador visual de disponibilidad de producto.
 * CH-M02-04 (Must Have, RF-09, RN-05).
 */
export function renderIndicadorDisponibilidad(
  productoId: number,
  nombre: string,
  stockDisponible: number,
  esCompuesto: boolean = false,
  stockInsumos: number = 0,
  stockMinimo: number = 0
): HTMLElement {
  const container = el('div', { class: 'indicador-disponibilidad card' });

  // Título del producto
  const productTitle = el('div', { class: 'indicador-producto' }, [
    el('span', { class: 'producto-nombre', text: nombre }),
  ]);
  container.appendChild(productTitle);

  // Determinar estado general
  const tieneStockSuficiente = stockDisponible > 0;
  const tieneInsumosSuficientes = stockInsumos >= (esCompuesto ? stockMinimo : 0);
  const disponibleTotal = tieneStockSuficiente && tieneInsumosSuficientes;

  // Color de la barra basado en el estado
  let barraClase = 'sufficiente';
  let estadoTexto = 'En stock';
  let estadoClase = 'ok';
  let porcentaje = '100';

  if (!tieneStockSuficiente) {
    barraClase = 'insuficiente';
    estadoTexto = 'Agotado';
    estadoClase = 'agotado';
    porcentaje = '0';
  } else if (!tieneInsumosSuficientes && esCompuesto) {
    barraClase = 'advertencia';
    estadoTexto = 'Faltan insumos';
    estadoClase = 'advertencia';
    porcentaje = Math.round((stockInsumos / Math.max(stockMinimo, 1)) * 100) + '%';
  } else {
    barraClase = 'sufficiente';
    estadoTexto = 'En stock';
    estadoClase = 'ok';
    porcentaje = '100';
  }

  // Barra de stock
  const barra = el('div', { class: `indicador-barra ${barraClase}` });
  const porcentajeTexto = el('span', { class: 'indicador-porcentaje', text: porcentaje });
  barra.appendChild(porcentajeTexto);

  const estadoEl = el('span', { class: `indicador-estado ${estadoClase}`, text: estadoTexto });
  barra.appendChild(estadoEl);

  container.appendChild(barra);

  // Mensaje de estado detallado
  const mensaje = el('div', { class: 'indicador-detalle muted' });
  if (esCompuesto) {
    mensaje.textContent = 'Suficientes insumos';
  } else if (!tieneStockSuficiente) {
    mensaje.textContent = 'Producto agotado - sin existencia disponible';
  } else {
    mensaje.textContent = 'Producto disponible';
  }
  container.appendChild(mensaje);

  // Indicador de stock de insumos si es compuesto
  if (esCompuesto) {
    const insumoBarra = el('div', { class: 'indicador-barra insumo' });
    const insumoPorcentaje = el('span', { class: 'indicador-porcentaje small', text: `${stockInsumos}+` });
    insumoBarra.appendChild(insumoPorcentaje);
    const insumoEstado = el('span', { class: 'indicador-estado small ok', text: stockInsumos >= stockMinimo ? 'OK' : 'Bajo' });
    insumoBarra.appendChild(insumoEstado);
    container.appendChild(insumoBarra);
  }

  return container;
}