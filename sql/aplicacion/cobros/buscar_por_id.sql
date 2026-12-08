SELECT p.id, p.folio, p.fecha_hora, p.socio_id, m.plan_id, p.metodo_pago_id, p.monto,
       p.efectivo_recibido, p.usuario_id, p.tipo_cobro::TEXT AS tipo_cobro
FROM pago AS p
JOIN membresia AS m ON m.pago_id = p.id
WHERE p.id = :id
