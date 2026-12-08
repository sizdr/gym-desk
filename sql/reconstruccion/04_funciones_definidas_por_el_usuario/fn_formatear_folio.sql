-- La aplicación no usa este archivo: la función se carga en su base con la migración
-- V6__funciones_y_procedimientos.sql. Para cambiarla en la aplicación hace falta una migración nueva.

-- F03 · Folio con su prefijo y el número rellenado con ceros: ('GYM-', 7, 4) → GYM-0007.
-- Un número más largo que el ancho se escribe completo, sin cortarse.
CREATE OR REPLACE FUNCTION fn_formatear_folio(p_prefijo varchar, p_numero bigint, p_ancho integer)
    RETURNS varchar
    LANGUAGE sql
    IMMUTABLE
AS $$
    SELECT p_prefijo || CASE
        WHEN length(p_numero::text) >= p_ancho THEN p_numero::text
        ELSE lpad(p_numero::text, p_ancho, '0')
    END;
$$;
