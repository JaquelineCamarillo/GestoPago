-- Ajuste de longitud de nombres para admitir hasta 60 caracteres (el nombre mas largo en Mexico supera 52 caracteres)
ALTER TABLE clientes ALTER COLUMN nombre TYPE VARCHAR(60);
ALTER TABLE clientes ALTER COLUMN segundo_nombre TYPE VARCHAR(60);
ALTER TABLE clientes ALTER COLUMN apellido_paterno TYPE VARCHAR(60);
ALTER TABLE clientes ALTER COLUMN apellido_materno TYPE VARCHAR(60);
