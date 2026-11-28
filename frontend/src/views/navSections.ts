import type { Role } from '../api/types';

/**
 * Áreas operativas de la aplicación y su identidad de color (wireframes).
 * Cada rol ve solo las áreas que le corresponden y entra directamente a la
 * pantalla de su operación: Atención (mesonero y administrador), Monitor de
 * Cocina (cocina), Caja (cajero y administrador), Inventario y Compras y
 * Administración (administrador).
 */
export interface NavArea {
  /** Clave estable de la ruta (`#/salon` ⇒ `salon`). */
  key: string;
  /** Nombre comercial del área. */
  label: string;
  href: string;
  /** Color de identidad del área. */
  color: string;
  /** Superficie clara del área (fondos de tarjetas). */
  surface: string;
  roles: readonly Role[];
}

export const NAV_AREAS: readonly NavArea[] = [
  {
    key: 'salon',
    label: 'Atención',
    href: '#/salon',
    color: '#4DA6FF',
    surface: '#EBF5FF',
    roles: ['admin', 'waiter', 'cashier'],
  },
  {
    key: 'kds',
    label: 'Cocina',
    href: '#/kds',
    color: '#FFD54F',
    surface: '#FFFDF0',
    roles: ['admin', 'kitchen'],
  },
  {
    key: 'caja',
    label: 'Caja',
    href: '#/caja',
    color: '#FF7F11',
    surface: '#FFF4E6',
    roles: ['admin', 'cashier'],
  },
  {
    key: 'inventario',
    label: 'Inventario y Compras',
    href: '#/inventario',
    color: '#4CAF50',
    surface: '#EEF7EF',
    roles: ['admin'],
  },
  {
    key: 'administracion',
    label: 'Administración',
    href: '#/administracion',
    color: '#78828C',
    surface: '#F1F3F5',
    roles: ['admin'],
  },
];

/** Áreas visibles para un rol, en el orden del catálogo. */
export function areasForRole(role: Role): NavArea[] {
  return NAV_AREAS.filter((area) => area.roles.includes(role));
}

/** Pantalla de entrada directa de cada rol tras iniciar sesión. */
export function homeHashForRole(role: Role): string {
  switch (role) {
    case 'kitchen':
      return '#/kds';
    case 'cashier':
      return '#/caja';
    default:
      return '#/salon';
  }
}
