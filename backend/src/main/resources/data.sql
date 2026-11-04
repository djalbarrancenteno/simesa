INSERT INTO usuarios (username, password_hash, nombre_completo, rol, activo)
VALUES ('admin', '$2a$10$XURPShQNCsLjp1ESc2laoObo9QZDhxz73hJPaEv7/cBha4pk0AgP.', 'Administrador Principal', 'ADMINISTRADOR', true)
ON CONFLICT (username) DO NOTHING;