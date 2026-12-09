SELECT id, nombre, duracion_dias, precio, referencia_mensual_id, activo
FROM plan_membresia
ORDER BY activo DESC, duracion_dias, lower(nombre), id
