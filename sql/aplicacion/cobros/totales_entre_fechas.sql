SELECT COUNT(*) AS cobros, COALESCE(SUM(monto), 0) AS total
FROM pago
WHERE fecha_hora >= :desde AND fecha_hora < :hasta
