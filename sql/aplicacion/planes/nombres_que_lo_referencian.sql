SELECT nombre
FROM plan_membresia
WHERE referencia_mensual_id = :id
ORDER BY LOWER(nombre)
