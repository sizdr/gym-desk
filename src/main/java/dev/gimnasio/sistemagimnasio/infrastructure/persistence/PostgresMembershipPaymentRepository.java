package dev.gimnasio.sistemagimnasio.infrastructure.persistence;

import dev.gimnasio.sistemagimnasio.application.port.out.MembershipPaymentRepository;
import dev.gimnasio.sistemagimnasio.domain.billing.ChargeKind;
import dev.gimnasio.sistemagimnasio.domain.billing.MembershipPayment;
import dev.gimnasio.sistemagimnasio.domain.payment.Folio;
import dev.gimnasio.sistemagimnasio.domain.shared.Money;
import org.jdbi.v3.core.Jdbi;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;

import static dev.gimnasio.sistemagimnasio.infrastructure.persistence.SqlFiles.sql;

/** {@code fecha_hora} es {@code timestamptz}: se guarda y se lee en la zona del equipo. */
public final class PostgresMembershipPaymentRepository implements MembershipPaymentRepository {
    private final Jdbi jdbi;
    private final ZoneId zone;

    public PostgresMembershipPaymentRepository(Jdbi jdbi) {
        this(jdbi, ZoneId.systemDefault());
    }

    public PostgresMembershipPaymentRepository(Jdbi jdbi, ZoneId zone) {
        this.jdbi = Objects.requireNonNull(jdbi, "jdbi");
        this.zone = Objects.requireNonNull(zone, "zone");
    }

    @Override
    public int count() {
        return jdbi.withHandle(handle -> handle.createQuery(sql("cobros/contar"))
                .mapTo(Integer.class)
                .one());
    }

    @Override
    public long register(NewCharge charge) {
        return jdbi.withHandle(handle -> handle.createQuery(sql("cobros/registrar"))
                .bind("socio", charge.memberId())
                .bind("plan", charge.planId())
                .bind("metodo", charge.paymentMethodId())
                .bind("usuario", charge.userId())
                .bind("recibido", charge.cashReceived() == null ? null : charge.cashReceived().amount())
                .bind("operacion", charge.operationId())
                .bind("inicio", charge.start())
                .mapTo(Long.class)
                .one());
    }

    @Override
    public Optional<RecordedPayment> findById(long id) {
        return jdbi.withHandle(handle -> handle.createQuery(sql("cobros/buscar_por_id"))
                .bind("id", id)
                .map((rs, ctx) -> {
                    BigDecimal received = rs.getBigDecimal("efectivo_recibido");
                    LocalDateTime dateTime = rs.getObject("fecha_hora", OffsetDateTime.class)
                            .atZoneSameInstant(zone).toLocalDateTime();
                    MembershipPayment payment = new MembershipPayment(
                            rs.getLong("id"),
                            new Folio(rs.getString("folio")),
                            dateTime,
                            rs.getLong("socio_id"),
                            rs.getLong("plan_id"),
                            rs.getLong("metodo_pago_id"),
                            new Money(rs.getBigDecimal("monto")),
                            received == null ? null : new Money(received),
                            rs.getLong("usuario_id"));
                    return new RecordedPayment(payment, ChargeKind.valueOf(rs.getString("tipo_cobro").toUpperCase(Locale.ROOT)));
                })
                .findOne());
    }

    @Override
    public Optional<Long> findIdByOperationId(String operationId) {
        return jdbi.withHandle(handle -> handle.createQuery(sql("cobros/buscar_por_operacion"))
                .bind("operacion", operationId)
                .mapTo(Long.class)
                .findOne());
    }

    @Override
    public List<Long> findRecentIds(int limit) {
        return jdbi.withHandle(handle -> handle.createQuery(sql("cobros/recientes"))
                .bind("limite", limit)
                .mapTo(Long.class)
                .list());
    }

    @Override
    public Totals totalsBetween(LocalDateTime from, LocalDateTime to) {
        return jdbi.withHandle(handle -> handle.createQuery(sql("cobros/totales_entre_fechas"))
                .bind("desde", from.atZone(zone).toOffsetDateTime())
                .bind("hasta", to.atZone(zone).toOffsetDateTime())
                .map((rs, ctx) -> new Totals(rs.getInt("cobros"), new Money(rs.getBigDecimal("total"))))
                .one());
    }
}
