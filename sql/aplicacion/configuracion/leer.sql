SELECT nombre_gimnasio,
       direccion,
       telefono,
       logotipo,
       leyenda_recibo,
       moneda,
       dias_aviso,
       dias_baja_automatica
FROM configuracion
WHERE id = 1
