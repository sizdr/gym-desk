SELECT nombre
FROM socio
WHERE LOWER(correo) = LOWER(:correo)
  AND (CAST(:excludeId AS BIGINT) IS NULL OR id <> CAST(:excludeId AS BIGINT))
