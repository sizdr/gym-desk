-- La aplicación no usa este archivo: la función, con sus triggers, se carga en su base con la migración
-- V6__funciones_y_procedimientos.sql. Para cambiarla en la aplicación hace falta una migración nueva.

-- T01 · Los cobros y las membresías son el historial del gimnasio: no se borran.
CREATE OR REPLACE FUNCTION fn_impedir_borrado()
    RETURNS trigger
    LANGUAGE plpgsql
AS $$
BEGIN
    RAISE EXCEPTION 'Los registros de % no se borran: son el historial de cobros.', TG_TABLE_NAME;
END;
$$;

CREATE TRIGGER trg_pago_sin_borrado
    BEFORE DELETE ON pago
    FOR EACH ROW EXECUTE FUNCTION fn_impedir_borrado();

CREATE TRIGGER trg_membresia_sin_borrado
    BEFORE DELETE ON membresia
    FOR EACH ROW EXECUTE FUNCTION fn_impedir_borrado();
