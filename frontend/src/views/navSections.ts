import type { Role } from '../api/types';

/** Estado de una sección dentro del Módulo 1. */
export type SectionStatus = 'available' | 'planned';

export interface NavSection {
  section: string;
  label: string;
  href: string;
  roles: readonly Role[];
  status: SectionStatus;
  description: string;
}

/**
 * Catálogo de secciones y su disponibilidad en el Módulo 1:
 *  - Panel, Usuarios y Terminales: entregados en esta fase.
 *  - Salón, Cocina (KDS) y Caja: módulos futuros (3, 4 y 5) que se muestran
 *    como "Módulo en desarrollo"; NO se simula su funcionalidad.
 * El menú se segmenta por rol (RBAC, RF-02).
 */
export const NAV_SECTIONS: readonly NavSection[] = [
  {
    section: 'panel',
    label: 'Panel',
    href: '#/panel',
    roles: ['admin', 'waiter', 'kitchen', 'cashier'],
    status: 'available',
    description: 'Identidad, estado de sesión y acceso a las secciones de su rol.',
  },
  {
    section: 'usuarios',
    label: 'Usuarios',
    href: '#/usuarios',
    roles: ['admin'],
    status: 'available',
    description: 'Gestión de cuentas, roles y control de acceso (RF-03).',
  },
  {
    section: 'terminales',
    label: 'Terminales',
    href: '#/terminales',
    roles: ['admin'],
    status: 'available',
    description: 'Registro, autorización y baja de dispositivos por área (RF-04).',
  },
  {
    section: 'salon',
    label: 'Salón',
    href: '#/salon',
    roles: ['admin', 'waiter'],
    status: 'available',
    description: 'Sectores, mesas, comandas y sincronización offline (Módulo 3).',
  },
  {
    section: 'reservas',
    label: 'Reservas',
    href: '#/reservas',
    roles: ['admin', 'waiter', 'cashier'],
    status: 'available',
    description: 'Libro de reservas: creación, edición, cancelación y conversión a comanda (Módulo 7).',
  },
  {
    section: 'cocina',
    label: 'Cocina (KDS)',
    href: '#/kds',
    roles: ['admin', 'kitchen'],
    status: 'available',
    description: 'Pantalla KDS: cola de despacho por área de preparación (Módulo 4).',
  },
  {
    section: 'caja',
    label: 'Caja',
    href: '#/caja',
    roles: ['admin', 'cashier'],
    status: 'available',
    description: 'Turnos de caja, cobros multimoneda y facturación (Módulo 5).',
  },
  {
    section: 'reportes',
    label: 'Reportes',
    href: '#/reportes',
    roles: ['admin'],
    status: 'available',
    description: 'Balance de caja, reporte operativo y exportación CSV/XLSX (Módulo 6).',
  },
  {
    section: 'configuracion',
    label: 'Configuración',
    href: '#/configuracion',
    roles: ['admin'],
    status: 'available',
    description: 'Identidad fiscal, tasa BCV, IVA/IGTF y logotipo institucional (Módulo 6).',
  },
];
