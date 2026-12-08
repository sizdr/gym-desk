UPDATE folio_secuencia
SET prefijo = :prefijo,
    ancho   = :ancho
WHERE serie = :serie
