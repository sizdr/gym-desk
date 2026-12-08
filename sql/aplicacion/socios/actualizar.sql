UPDATE socio
SET nombre     = :nombre,
    telefono   = :telefono,
    correo     = :correo,
    fecha_alta = :alta
WHERE id = :id
