SELECT id, nombre, nombre_usuario, rol::TEXT AS rol, activo
FROM usuario
ORDER BY activo DESC, lower(nombre), id
