UPDATE usuario
SET nombre         = :nombre,
    nombre_usuario = :usuario,
    rol            = CAST(:rol AS rol_usuario),
    activo         = :activo
WHERE id = :id
