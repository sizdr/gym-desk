SELECT id, nombre, es_efectivo, activo
FROM metodo_pago
WHERE activo OR :includeInactive
ORDER BY LOWER(nombre), id
