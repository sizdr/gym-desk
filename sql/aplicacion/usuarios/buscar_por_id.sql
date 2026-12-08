SELECT id, nombre, nombre_usuario, rol::TEXT AS rol, activo
FROM usuario
WHERE id = :id
