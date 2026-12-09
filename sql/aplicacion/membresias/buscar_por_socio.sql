SELECT id, socio_id, plan_id, pago_id, fecha_inicio, fecha_vencimiento
FROM membresia
WHERE socio_id = :socio
ORDER BY fecha_inicio, id
