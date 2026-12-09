SELECT COUNT(*)
FROM usuario
WHERE activo
  AND rol = 'administrador'
