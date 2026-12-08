SELECT EXISTS (SELECT 1 FROM pago WHERE metodo_pago_id = :id)
