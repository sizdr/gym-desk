SELECT tipo, inicio, vencimiento
FROM fn_calcular_cobro(:socio, CAST(:plan AS bigint), CAST(:inicio AS date), :fecha)
