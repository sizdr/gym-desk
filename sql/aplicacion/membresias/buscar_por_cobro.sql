SELECT id, socio_id, plan_id, pago_id, fecha_inicio, fecha_vencimiento
FROM membresia
WHERE pago_id = :pago
