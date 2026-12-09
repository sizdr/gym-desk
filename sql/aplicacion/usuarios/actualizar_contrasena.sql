UPDATE usuario
SET contrasena_hash = :hash
WHERE id = :id
