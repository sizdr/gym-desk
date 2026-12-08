package dev.gimnasio.sistemagimnasio.infrastructure.persistence;

import dev.gimnasio.sistemagimnasio.application.port.out.MembershipRepository;
import dev.gimnasio.sistemagimnasio.domain.billing.ChargeKind;
import dev.gimnasio.sistemagimnasio.domain.member.MemberStatus;
import dev.gimnasio.sistemagimnasio.domain.member.Membership;
import org.jdbi.v3.core.Jdbi;
import org.jdbi.v3.core.statement.StatementContext;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;

import static dev.gimnasio.sistemagimnasio.infrastructure.persistence.SqlFiles.sql;

public final class PostgresMembershipRepository implements MembershipRepository {
    private final Jdbi jdbi;

    public PostgresMembershipRepository(Jdbi jdbi) {
        this.jdbi = Objects.requireNonNull(jdbi, "jdbi");
    }

    @Override
    public List<Membership> findByMember(long memberId) {
        return jdbi.withHandle(handle -> handle.createQuery(sql("membresias/buscar_por_socio"))
                .bind("socio", memberId)
                .map(PostgresMembershipRepository::map)
                .list());
    }

    @Override
    public Optional<Standing> findStanding(long memberId, LocalDate date) {
        return jdbi.withHandle(handle -> handle.createQuery(sql("membresias/vigencia_de_socio"))
                .bind("socio", memberId)
                .bind("fecha", date)
                .map(PostgresMembershipRepository::mapStanding)
                .findOne());
    }

    @Override
    public ChargePeriod chargePeriod(long memberId, Long planId, LocalDate start, LocalDate date) {
        return jdbi.withHandle(handle -> handle.createQuery(sql("membresias/periodo_del_cobro"))
                .bind("socio", memberId)
                .bind("plan", planId)
                .bind("inicio", start)
                .bind("fecha", date)
                .map((rs, ctx) -> new ChargePeriod(
                        ChargeKind.valueOf(rs.getString("tipo").toUpperCase(Locale.ROOT)),
                        rs.getObject("inicio", LocalDate.class),
                        rs.getObject("vencimiento", LocalDate.class)))
                .one());
    }

    @Override
    public Optional<Membership> findByPayment(long paymentId) {
        return jdbi.withHandle(handle -> handle.createQuery(sql("membresias/buscar_por_cobro"))
                .bind("pago", paymentId)
                .map(PostgresMembershipRepository::map)
                .findOne());
    }

    private static Standing mapStanding(ResultSet rs, StatementContext ctx) throws SQLException {
        return new Standing(map(rs, ctx), MemberStatus.valueOf(rs.getString("estado")));
    }

    private static Membership map(ResultSet rs, StatementContext ctx) throws SQLException {
        return new Membership(
                rs.getLong("id"),
                rs.getLong("socio_id"),
                rs.getLong("plan_id"),
                rs.getLong("pago_id"),
                rs.getObject("fecha_inicio", LocalDate.class),
                rs.getObject("fecha_vencimiento", LocalDate.class));
    }
}
