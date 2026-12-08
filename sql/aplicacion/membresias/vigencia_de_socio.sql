SELECT id, socio_id, plan_id, pago_id, fecha_inicio, fecha_vencimiento,
       fn_estado_socio(socio_id, :fecha) AS estado
FROM membresia
WHERE socio_id = :socio
ORDER BY fecha_vencimiento DESC, id DESC
LIMIT 1
