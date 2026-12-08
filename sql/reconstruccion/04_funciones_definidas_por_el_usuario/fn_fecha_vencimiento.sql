-- La aplicación no usa este archivo: la función se carga en su base con la migración
-- V6__funciones_y_procedimientos.sql. Para cambiarla en la aplicación hace falta una migración nueva.

-- F01 · Fecha de vencimiento de una membresía: el inicio más la duración del plan.
-- Un plan de 30 días que empieza el 01/11 vence el 01/12.
CREATE OR REPLACE FUNCTION fn_fecha_vencimiento(p_inicio date, p_plan_id bigint)
    RETURNS date
    LANGUAGE plpgsql
    STABLE
AS $$
DECLARE
    v_duracion integer;
BEGIN
    SELECT duracion_dias INTO v_duracion FROM plan_membresia WHERE id = p_plan_id;
    IF v_duracion IS NULL THEN
        RAISE EXCEPTION 'El plan % no existe.', p_plan_id;
    END IF;
    RETURN p_inicio + v_duracion;
END;
$$;
