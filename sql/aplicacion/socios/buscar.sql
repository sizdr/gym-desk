WITH vigencia AS (
    SELECT s.id, s.nombre, s.telefono, s.correo, s.fecha_alta,
           m.id AS membresia_id, m.plan_id, m.pago_id, m.fecha_inicio, m.fecha_vencimiento,
           m.fecha_vencimiento - :fecha AS dias_restantes,
           p.nombre AS plan,
           fn_estado_socio(s.id, :fecha) AS estado,
           translate(lower(s.nombre), 'áéíóúüñ', 'aeiouun') AS nombre_sin_acentos
    FROM socio s
    LEFT JOIN LATERAL (
        SELECT *
        FROM membresia
        WHERE socio_id = s.id
        ORDER BY fecha_vencimiento DESC, id DESC
        LIMIT 1
    ) m ON true
    LEFT JOIN plan_membresia p ON p.id = m.plan_id
)
SELECT *, COUNT(*) OVER () AS coincidencias
FROM vigencia
WHERE (CAST(:estado AS varchar) IS NULL OR estado = :estado)
  AND (strpos(nombre_sin_acentos, translate(lower(:texto), 'áéíóúüñ', 'aeiouun')) > 0
       OR strpos(lower(correo), lower(:texto)) > 0
       -- El teléfono se busca con 3 dígitos o más, con o sin espacios y guiones.
       OR (translate(:texto, ' -', '') ~ '^[0-9]{3,}$' AND strpos(telefono, translate(:texto, ' -', '')) > 0))
ORDER BY
    -- VENCIMIENTO: cubiertos del más próximo; vencidos del más reciente; al final, sin membresía.
    CASE WHEN :orden = 'VENCIMIENTO' THEN dias_restantes < 0 END,
    CASE WHEN :orden = 'VENCIMIENTO' THEN abs(dias_restantes) END,
    nombre_sin_acentos,
    id
LIMIT CAST(:limite AS bigint)
