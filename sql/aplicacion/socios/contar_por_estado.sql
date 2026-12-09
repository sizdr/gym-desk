SELECT fn_estado_socio(id, :fecha) AS estado, COUNT(*) AS socios
FROM socio
GROUP BY 1
