package dev.gimnasio.sistemagimnasio.domain.billing;

/** Qué representa un cobro según el estado del socio en ese momento; decide dónde empieza la vigencia. Lo calcula {@code fn_calcular_cobro}. */
public enum ChargeKind {
    /** Nunca había pagado: empieza el día elegido (hoy por defecto). */
    PRIMERA,
    /** Sigue cubierto: el nuevo periodo empieza el día en que termina el actual. */
    RENOVACION_ANTICIPADA,
    /** Ya venció pero no ha pasado a baja: empieza hoy. */
    RENOVACION_VENCIDA,
    /** Estaba en baja: empieza hoy. */
    REACTIVACION
}
