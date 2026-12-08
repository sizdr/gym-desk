UPDATE configuracion
SET nombre_gimnasio      = :nombre,
    direccion            = :direccion,
    telefono             = :telefono,
    logotipo             = :logotipo,
    leyenda_recibo       = :leyenda,
    moneda               = :moneda,
    dias_aviso           = :aviso,
    dias_baja_automatica = :baja
WHERE id = 1
