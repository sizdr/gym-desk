-- La aplicación no usa este archivo: la función se carga en su base con la migración
-- V7__calcular_cobro.sql. Para cambiarla en la aplicación hace falta una migración nueva.

-- F04 · Lo que resulta de cobrarle hoy un plan a un socio: tipo de cobro, inicio y vencimiento de la vigencia.
--   SIN_MEMBRESIA → primera: empieza en p_inicio, o en p_fecha.
--   VIGENTE o POR_VENCER → renovación anticipada: empieza el día en que termina la vigente.
--   VENCIDA → renovación vencida: empieza en p_fecha.  BAJA → reactivación: empieza en p_fecha.
-- La usan la vista previa de la aplicación y sp_registrar_cobro. Sin plan, el vencimiento queda vacío.
CREATE OR REPLACE FUNCTION fn_calcular_cobro(
    p_socio_id bigint,
    p_plan_id  bigint,
    p_inicio   date DEFAULT NULL,
    p_fecha    date DEFAULT CURRENT_DATE)
    RETURNS TABLE (tipo tipo_cobro, inicio date, vencimiento date)
    LANGUAGE plpgsql
    STABLE
AS $$
BEGIN
    inicio := p_fecha;
    CASE fn_estado_socio(p_socio_id, p_fecha)
        WHEN 'SIN_MEMBRESIA' THEN
            tipo := 'primera';
            inicio := COALESCE(p_inicio, p_fecha);
        WHEN 'VIGENTE', 'POR_VENCER' THEN
            tipo := 'renovacion_anticipada';
            SELECT MAX(fecha_vencimiento) INTO inicio FROM membresia WHERE socio_id = p_socio_id;
        WHEN 'VENCIDA' THEN
            tipo := 'renovacion_vencida';
        ELSE
            tipo := 'reactivacion';
    END CASE;
    IF p_plan_id IS NOT NULL THEN
        vencimiento := fn_fecha_vencimiento(inicio, p_plan_id);
    END IF;
    RETURN NEXT;
END;
$$;
