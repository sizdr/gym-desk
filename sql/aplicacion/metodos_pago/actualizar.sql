UPDATE metodo_pago
SET nombre      = :nombre,
    es_efectivo = :efectivo,
    activo      = :activo
WHERE id = :id
