-- Semilla del Módulo 1 (CH-M01-04): roles RBAC y usuario administrador inicial.
-- Se ejecuta tras el DDL de Hibernate gracias a spring.jpa.defer-datasource-initialization=true.
-- Todas las inserciones usan INSERT ... SELECT ... WHERE NOT EXISTS para ser idempotentes en H2 y PostgreSQL.

-- 1) Roles válidos del sistema (Diccionario de Datos §2.1)
INSERT INTO roles (name, description, created_at, updated_at, sync_status)
SELECT 'admin', 'Administrador: acceso total a usuarios, terminales, parámetros y respaldos del sistema.', NOW(), NOW(), 'ACTIVE'
WHERE NOT EXISTS (SELECT 1 FROM roles WHERE name = 'admin');

INSERT INTO roles (name, description, created_at, updated_at, sync_status)
SELECT 'waiter', 'Mesonero: apertura y edición de comandas en salón y atención de mesas.', NOW(), NOW(), 'ACTIVE'
WHERE NOT EXISTS (SELECT 1 FROM roles WHERE name = 'waiter');

INSERT INTO roles (name, description, created_at, updated_at, sync_status)
SELECT 'kitchen', 'Cocina/Barra: visualización y preparación de pedidos en pantalla KDS.', NOW(), NOW(), 'ACTIVE'
WHERE NOT EXISTS (SELECT 1 FROM roles WHERE name = 'kitchen');

INSERT INTO roles (name, description, created_at, updated_at, sync_status)
SELECT 'cashier', 'Cajero: turnos de caja, cobros y facturación de comandas.', NOW(), NOW(), 'ACTIVE'
WHERE NOT EXISTS (SELECT 1 FROM roles WHERE name = 'cashier');

-- 2) Usuario administrador inicial (contraseña por defecto: admin123, hash bcrypt RNF-04).
--    El hash se verifica en la prueba SeedPasswordTest.
INSERT INTO users (username, password_hash, full_name, role_id, is_active, created_at, updated_at, sync_status)
SELECT 'admin',
       '$2a$10$dJYdaY8fKO/kq5SRtYjG0e.Gi.WtaogeeQt.eZYujdUNiZZi0NjRm',
       'Administrador Principal',
       r.id,
       true,
       NOW(),
       NOW(),
       'ACTIVE'
FROM roles r
WHERE r.name = 'admin'
AND NOT EXISTS (SELECT 1 FROM users WHERE username = 'admin');