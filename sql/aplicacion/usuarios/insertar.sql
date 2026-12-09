INSERT INTO usuario (nombre, nombre_usuario, contrasena_hash, rol, activo)
VALUES (:nombre, :usuario, :hash, CAST(:rol AS rol_usuario), :activo)
