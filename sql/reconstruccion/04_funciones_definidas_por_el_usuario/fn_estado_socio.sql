-- La aplicación no usa este archivo: la función se carga en su base con la migración
-- V6__funciones_y_procedimientos.sql. Para cambiarla en la aplicación hace falta una migración nueva.

-- F02 · Estado de un socio en una fecha: SIN_MEMBRESIA, VIGENTE, POR_VENCER, VENCIDA o BAJA.
-- Se calcula con su último vencimiento y los plazos de configuracion; el estado nunca se guarda.
CREATE OR REPLACE FUNCTION fn_estado_socio(p_socio_id bigint, p_fecha date DEFAULT CURRENT_DATE)
    RETURNS varchar
    LANGUAGE plpgsql
    STABLE
AS $$
DECLARE
    v_vencimiento date;
    v_aviso       integer;
    v_baja        integer;
    v_dias        integer;
BEGIN
    SELECT MAX(fecha_vencimiento) INTO v_vencimiento FROM membresia WHERE socio_id = p_socio_id;
    IF v_vencimiento IS NULL THEN
        RETURN 'SIN_MEMBRESIA';
    END IF;
    SELECT dias_aviso, dias_baja_automatica INTO v_aviso, v_baja FROM configuracion WHERE id = 1;
    v_dias := v_vencimiento - p_fecha;
    IF v_dias >= 0 THEN
        RETURN CASE WHEN v_dias <= v_aviso THEN 'POR_VENCER' ELSE 'VIGENTE' END;
    END IF;
    RETURN CASE WHEN -v_dias >= v_baja THEN 'BAJA' ELSE 'VENCIDA' END;
END;
$$;
