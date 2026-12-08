UPDATE plan_membresia
SET nombre                = :nombre,
    duracion_dias         = :duracion,
    precio                = :precio,
    referencia_mensual_id = :referencia,
    activo                = :activo
WHERE id = :id
