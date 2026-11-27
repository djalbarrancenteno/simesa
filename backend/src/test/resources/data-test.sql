-- Semilla para las pruebas (CH-M01-04): roles RBAC y usuario administrador inicial.
-- Versión compatible con H2 usada por @SpringBootTest: apunta a este archivo con
-- spring.sql.init.data-locations (el data.sql principal usa ON CONFLICT de
-- PostgreSQL, no soportado por H2, y sus inserciones no incluyen las columnas
-- NOT NULL updated_at / sync_status de Auditable).
-- Las inserciones son idempotentes mediante NOT EXISTS para poder re-ejecutarse.

-- 1) Roles válidos del sistema (Diccionario de Datos §2.1)
INSERT INTO roles (name, description, created_at, updated_at, sync_status)
SELECT 'admin', 'Administrador: acceso total a usuarios, terminales, parametros y respaldos del sistema.', NOW(), NOW(), 'PENDING'
WHERE NOT EXISTS (SELECT 1 FROM roles WHERE name = 'admin');

INSERT INTO roles (name, description, created_at, updated_at, sync_status)
SELECT 'waiter', 'Mesonero: apertura y edicion de comandas en salon y atencion de mesas.', NOW(), NOW(), 'PENDING'
WHERE NOT EXISTS (SELECT 1 FROM roles WHERE name = 'waiter');

INSERT INTO roles (name, description, created_at, updated_at, sync_status)
SELECT 'kitchen', 'Cocina/Barra: visualizacion y preparacion de pedidos en pantalla KDS.', NOW(), NOW(), 'PENDING'
WHERE NOT EXISTS (SELECT 1 FROM roles WHERE name = 'kitchen');

INSERT INTO roles (name, description, created_at, updated_at, sync_status)
SELECT 'cashier', 'Cajero: turnos de caja, cobros y facturacion de comandas.', NOW(), NOW(), 'PENDING'
WHERE NOT EXISTS (SELECT 1 FROM roles WHERE name = 'cashier');

-- 2) Usuario administrador inicial (contrasena por defecto: admin123, hash bcrypt RNF-04)
INSERT INTO users (username, password_hash, full_name, role_id, is_active, created_at, updated_at, sync_status)
SELECT 'admin',
       '$2a$10$XURPShQNCsLjp1ESc2laoObo9QZDhxz73hJPaEv7/cBha4pk0AgP.',
       'Administrador Principal',
       r.id,
       TRUE,
       NOW(),
       NOW(),
       'PENDING'
FROM roles r
WHERE r.name = 'admin'
  AND NOT EXISTS (SELECT 1 FROM users WHERE username = 'admin');
