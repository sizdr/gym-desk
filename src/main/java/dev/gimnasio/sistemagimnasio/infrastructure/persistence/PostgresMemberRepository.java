package dev.gimnasio.sistemagimnasio.infrastructure.persistence;

import dev.gimnasio.sistemagimnasio.application.port.out.MemberRepository;
import dev.gimnasio.sistemagimnasio.application.port.out.MembershipRepository.Standing;
import dev.gimnasio.sistemagimnasio.application.readmodel.MemberSort;
import dev.gimnasio.sistemagimnasio.application.readmodel.SearchMembersQuery;
import dev.gimnasio.sistemagimnasio.domain.member.Email;
import dev.gimnasio.sistemagimnasio.domain.member.Member;
import dev.gimnasio.sistemagimnasio.domain.member.MemberStatus;
import dev.gimnasio.sistemagimnasio.domain.member.Membership;
import dev.gimnasio.sistemagimnasio.domain.member.Phone;
import org.jdbi.v3.core.Jdbi;

import java.time.LocalDate;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;

import static dev.gimnasio.sistemagimnasio.infrastructure.persistence.SqlFiles.sql;

public final class PostgresMemberRepository implements MemberRepository {
    private final Jdbi jdbi;

    public PostgresMemberRepository(Jdbi jdbi) {
        this.jdbi = Objects.requireNonNull(jdbi, "jdbi");
    }

    @Override
    public Optional<Member> findById(long id) {
        return jdbi.withHandle(handle -> handle.createQuery(sql("socios/buscar_por_id"))
                .bind("id", id)
                .map(PostgresMemberRepository::map)
                .findOne());
    }

    @Override
    public Matches search(SearchMembersQuery query, LocalDate date) {
        AtomicInteger total = new AtomicInteger();
        List<Match> found = jdbi.withHandle(handle -> handle.createQuery(sql("socios/buscar"))
                .bind("fecha", date)
                .bind("texto", query.text() == null ? "" : query.text().strip())
                .bind("estado", query.status() == null ? null : query.status().name())
                .bind("orden", (query.sort() == null ? MemberSort.VENCIMIENTO : query.sort()).name())
                .bind("limite", query.limit())
                .map((rs, ctx) -> {
                    total.set(rs.getInt("coincidencias"));
                    return mapMatch(rs, ctx);
                })
                .list());
        return new Matches(found, total.get());
    }

    @Override
    public Map<MemberStatus, Integer> countByStatus(LocalDate date) {
        Map<MemberStatus, Integer> counts = new EnumMap<>(MemberStatus.class);
        jdbi.useHandle(handle -> handle.createQuery(sql("socios/contar_por_estado"))
                .bind("fecha", date)
                .map((rs, ctx) -> Map.entry(MemberStatus.valueOf(rs.getString("estado")), rs.getInt("socios")))
                .forEach(entry -> counts.put(entry.getKey(), entry.getValue())));
        return counts;
    }

    @Override
    public Optional<String> nameWithEmail(String email, Long excludeId) {
        return jdbi.withHandle(handle -> handle.createQuery(sql("socios/nombre_con_correo"))
                .bind("correo", email)
                .bind("excludeId", excludeId)
                .mapTo(String.class)
                .findFirst());
    }

    @Override
    public Member insert(Member member) {
        long id = jdbi.withHandle(handle -> handle.createUpdate(sql("socios/insertar"))
                .bind("nombre", member.fullName())
                .bind("telefono", member.phone().value())
                .bind("correo", member.email() == null ? null : member.email().value())
                .bind("alta", member.joinDate())
                .executeAndReturnGeneratedKeys("id")
                .mapTo(Long.class)
                .one());
        return new Member(id, member.fullName(), member.phone(), member.email(), member.joinDate());
    }

    @Override
    public void update(Member member) {
        int updated = jdbi.withHandle(handle -> handle.createUpdate(sql("socios/actualizar"))
                .bind("id", member.id())
                .bind("nombre", member.fullName())
                .bind("telefono", member.phone().value())
                .bind("correo", member.email() == null ? null : member.email().value())
                .bind("alta", member.joinDate())
                .execute());
        if (updated != 1) {
            throw new IllegalStateException("No existe el socio " + member.id() + ".");
        }
    }

    @Override
    public boolean hasPayments(long id) {
        return jdbi.withHandle(handle -> handle.createQuery(sql("socios/tiene_cobros"))
                .bind("id", id)
                .mapTo(Boolean.class)
                .one());
    }

    @Override
    public void delete(long id) {
        jdbi.useHandle(handle -> handle.createUpdate(sql("socios/eliminar")).bind("id", id).execute());
    }

    private static Match mapMatch(java.sql.ResultSet rs, org.jdbi.v3.core.statement.StatementContext ctx)
            throws java.sql.SQLException {
        Member member = map(rs, ctx);
        MemberStatus status = MemberStatus.valueOf(rs.getString("estado"));
        if (status == MemberStatus.SIN_MEMBRESIA) {
            return new Match(member, null, null);
        }
        Membership latest = new Membership(
                rs.getLong("membresia_id"),
                member.id(),
                rs.getLong("plan_id"),
                rs.getLong("pago_id"),
                rs.getObject("fecha_inicio", LocalDate.class),
                rs.getObject("fecha_vencimiento", LocalDate.class));
        return new Match(member, new Standing(latest, status), rs.getString("plan"));
    }

    private static Member map(java.sql.ResultSet rs, org.jdbi.v3.core.statement.StatementContext ctx)
            throws java.sql.SQLException {
        String email = rs.getString("correo");
        return new Member(
                rs.getLong("id"),
                rs.getString("nombre"),
                new Phone(rs.getString("telefono").strip()),
                email == null ? null : new Email(email),
                rs.getObject("fecha_alta", LocalDate.class));
    }
}
