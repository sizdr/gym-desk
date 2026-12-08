package dev.gimnasio.sistemagimnasio.infrastructure.persistence;

import dev.gimnasio.sistemagimnasio.application.port.out.PaymentMethodRepository;
import dev.gimnasio.sistemagimnasio.domain.payment.PaymentMethod;
import org.jdbi.v3.core.Jdbi;
import org.jdbi.v3.core.statement.StatementContext;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

import static dev.gimnasio.sistemagimnasio.infrastructure.persistence.SqlFiles.sql;

public final class PostgresPaymentMethodRepository implements PaymentMethodRepository {
    private final Jdbi jdbi;

    public PostgresPaymentMethodRepository(Jdbi jdbi) {
        this.jdbi = Objects.requireNonNull(jdbi, "jdbi");
    }

    @Override
    public List<PaymentMethod> findAll(boolean includeInactive) {
        return jdbi.withHandle(handle -> handle.createQuery(sql("metodos_pago/buscar_todos"))
                .bind("includeInactive", includeInactive)
                .map(PostgresPaymentMethodRepository::map)
                .list());
    }

    @Override
    public Optional<PaymentMethod> findById(long id) {
        return jdbi.withHandle(handle -> handle.createQuery(sql("metodos_pago/buscar_por_id"))
                .bind("id", id)
                .map(PostgresPaymentMethodRepository::map)
                .findOne());
    }

    @Override
    public boolean existsByName(String name, Long excludeId) {
        return jdbi.withHandle(handle -> handle.createQuery(sql("metodos_pago/existe_nombre"))
                .bind("nombre", name)
                .bind("excludeId", excludeId)
                .mapTo(Boolean.class)
                .one());
    }

    @Override
    public int countActive() {
        return jdbi.withHandle(handle -> handle.createQuery(sql("metodos_pago/contar_activos"))
                .mapTo(Integer.class)
                .one());
    }

    @Override
    public PaymentMethod insert(PaymentMethod method) {
        long id = jdbi.withHandle(handle -> handle.createUpdate(sql("metodos_pago/insertar"))
                .bind("nombre", method.name())
                .bind("efectivo", method.cash())
                .bind("activo", method.active())
                .executeAndReturnGeneratedKeys("id")
                .mapTo(Long.class)
                .one());
        return new PaymentMethod(id, method.name(), method.cash(), method.active());
    }

    @Override
    public void update(PaymentMethod method) {
        int updated = jdbi.withHandle(handle -> handle.createUpdate(sql("metodos_pago/actualizar"))
                .bind("id", method.id())
                .bind("nombre", method.name())
                .bind("efectivo", method.cash())
                .bind("activo", method.active())
                .execute());
        if (updated != 1) {
            throw new IllegalStateException("No existe el método de pago " + method.id() + ".");
        }
    }

    @Override
    public boolean isUsed(long id) {
        return jdbi.withHandle(handle -> handle.createQuery(sql("metodos_pago/tiene_cobros"))
                .bind("id", id)
                .mapTo(Boolean.class)
                .one());
    }

    @Override
    public void delete(long id) {
        jdbi.useHandle(handle -> handle.createUpdate(sql("metodos_pago/eliminar"))
                .bind("id", id)
                .execute());
    }

    private static PaymentMethod map(ResultSet rs, StatementContext ctx) throws SQLException {
        return new PaymentMethod(
                rs.getLong("id"),
                rs.getString("nombre"),
                rs.getBoolean("es_efectivo"),
                rs.getBoolean("activo"));
    }
}
