-- ---------- El cálculo del cobro en una sola función ----------
-- fn_calcular_cobro reúne las reglas que estaban en sp_registrar_cobro y, repetidas, en la aplicación.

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

-- P01 · Registrar el cobro de una membresía en una sola operación, con las reglas del gimnasio:
--   1. Si la operación ya se registró (mismo p_operacion_id), devuelve ese cobro y no cobra otra vez.
--   2. El socio debe existir; se bloquea su fila para que dos cobros simultáneos no calculen lo mismo.
--   3. El plan y el método de pago deben existir y estar activos.
--   4. En efectivo, lo recibido es obligatorio y debe cubrir el precio; en otro método se ignora.
--   5. El tipo de cobro y la vigencia los decide fn_calcular_cobro; la primera no empieza antes de la fecha de alta.
--   6. Toma el siguiente folio de la serie COBRO (UPDATE ... RETURNING, nunca MAX + 1).
--   7. Inserta el pago con el precio actual del plan y su membresía.
-- Devuelve el id y el folio del pago en p_pago_id y p_folio.
CREATE OR REPLACE PROCEDURE sp_registrar_cobro(
    IN p_socio_id          bigint,
    IN p_plan_id           bigint,
    IN p_metodo_pago_id    bigint,
    IN p_usuario_id        bigint,
    IN p_efectivo_recibido numeric,
    IN p_operacion_id      varchar,
    IN p_inicio            date,
    INOUT p_pago_id        bigint,
    INOUT p_folio          varchar)
    LANGUAGE plpgsql
AS $$
DECLARE
    v_fecha_alta  date;
    v_precio      numeric(12,2);
    v_plan_activo boolean;
    v_es_efectivo boolean;
    v_metodo_act  boolean;
    v_tipo        tipo_cobro;
    v_inicio      date;
    v_vencimiento date;
    v_efectivo    numeric(12,2);
    v_prefijo     varchar;
    v_numero      bigint;
    v_ancho       integer;
BEGIN
    -- 1. Operación repetida.
    IF p_operacion_id IS NOT NULL THEN
        SELECT id, folio INTO p_pago_id, p_folio FROM pago WHERE operacion_id = p_operacion_id;
        IF FOUND THEN
            RETURN;
        END IF;
    END IF;

    -- 2. Socio.
    SELECT fecha_alta INTO v_fecha_alta FROM socio WHERE id = p_socio_id FOR UPDATE;
    IF NOT FOUND THEN
        RAISE EXCEPTION 'El socio no existe.';
    END IF;

    -- 3. Plan y método de pago.
    SELECT precio, activo INTO v_precio, v_plan_activo FROM plan_membresia WHERE id = p_plan_id;
    IF NOT FOUND OR NOT v_plan_activo THEN
        RAISE EXCEPTION 'Ese plan no existe o está inactivo; elige otro.';
    END IF;
    SELECT es_efectivo, activo INTO v_es_efectivo, v_metodo_act FROM metodo_pago WHERE id = p_metodo_pago_id;
    IF NOT FOUND OR NOT v_metodo_act THEN
        RAISE EXCEPTION 'Ese método de pago no existe o ya no está disponible.';
    END IF;

    -- 4. Efectivo.
    IF v_es_efectivo THEN
        IF p_efectivo_recibido IS NULL THEN
            RAISE EXCEPTION 'Escribe cuánto efectivo recibiste.';
        END IF;
        IF p_efectivo_recibido < v_precio THEN
            RAISE EXCEPTION 'El efectivo recibido no cubre el total.';
        END IF;
        v_efectivo := p_efectivo_recibido;
    END IF;

    -- 5. Tipo de cobro y vigencia.
    SELECT c.tipo, c.inicio, c.vencimiento INTO v_tipo, v_inicio, v_vencimiento
    FROM fn_calcular_cobro(p_socio_id, p_plan_id, p_inicio) c;
    IF v_tipo = 'primera' AND v_inicio < v_fecha_alta THEN
        RAISE EXCEPTION 'El inicio no puede ser anterior a la fecha de alta (%).', to_char(v_fecha_alta, 'DD/MM/YYYY');
    END IF;

    -- 6. Siguiente folio.
    UPDATE folio_secuencia SET ultimo = ultimo + 1 WHERE serie = 'COBRO'
        RETURNING prefijo, ultimo, ancho INTO v_prefijo, v_numero, v_ancho;
    IF NOT FOUND THEN
        RAISE EXCEPTION 'Falta la serie de folios COBRO.';
    END IF;
    p_folio := fn_formatear_folio(v_prefijo, v_numero, v_ancho);

    -- 7. Pago y membresía.
    INSERT INTO pago (folio, socio_id, usuario_id, metodo_pago_id, monto, efectivo_recibido, tipo_cobro, operacion_id)
    VALUES (p_folio, p_socio_id, p_usuario_id, p_metodo_pago_id, v_precio, v_efectivo, v_tipo, p_operacion_id)
    RETURNING id INTO p_pago_id;

    INSERT INTO membresia (socio_id, plan_id, pago_id, fecha_inicio, fecha_vencimiento)
    VALUES (p_socio_id, p_plan_id, p_pago_id, v_inicio, v_vencimiento);
END;
$$;
