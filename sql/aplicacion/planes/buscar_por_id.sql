SELECT id, nombre, duracion_dias, precio, referencia_mensual_id, activo
FROM plan_membresia
WHERE id = :id
