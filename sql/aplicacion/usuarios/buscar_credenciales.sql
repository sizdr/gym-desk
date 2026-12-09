SELECT id, nombre, nombre_usuario, rol::TEXT AS rol, activo, contrasena_hash
FROM usuario
WHERE LOWER(nombre_usuario) = LOWER(:username)
