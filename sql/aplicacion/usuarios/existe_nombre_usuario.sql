SELECT EXISTS (
    SELECT 1
    FROM usuario
    WHERE LOWER(nombre_usuario) = LOWER(:username)
      AND (CAST(:excludeId AS BIGINT) IS NULL OR id <> CAST(:excludeId AS BIGINT))
)
