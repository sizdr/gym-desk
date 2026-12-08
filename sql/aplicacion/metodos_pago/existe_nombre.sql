SELECT EXISTS (
    SELECT 1
    FROM metodo_pago
    WHERE LOWER(nombre) = LOWER(:nombre)
      AND (CAST(:excludeId AS BIGINT) IS NULL OR id <> CAST(:excludeId AS BIGINT))
)
