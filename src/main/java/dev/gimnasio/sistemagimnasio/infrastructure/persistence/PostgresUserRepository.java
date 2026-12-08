package dev.gimnasio.sistemagimnasio.infrastructure.persistence;

import dev.gimnasio.sistemagimnasio.application.port.out.UserCredentials;
import dev.gimnasio.sistemagimnasio.application.port.out.UserRepository;
import dev.gimnasio.sistemagimnasio.domain.user.Role;
import dev.gimnasio.sistemagimnasio.domain.user.User;
import org.jdbi.v3.core.Jdbi;
import org.jdbi.v3.core.statement.StatementContext;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;

import static dev.gimnasio.sistemagimnasio.infrastructure.persistence.SqlFiles.sql;

public final class PostgresUserRepository implements UserRepository {
    private final Jdbi jdbi;

    public PostgresUserRepository(Jdbi jdbi) {
        this.jdbi = Objects.requireNonNull(jdbi, "jdbi");
    }

    /** Sin distinguir mayúsculas, igual que el índice único de nombre_usuario. */
    @Override
    public Optional<UserCredentials> findCredentialsByUsername(String username) {
        return jdbi.withHandle(handle -> handle.createQuery(sql("usuarios/buscar_credenciales"))
                .bind("username", username)
                .map(PostgresUserRepository::mapCredentials)
                .findOne());
    }

    @Override
    public Optional<User> findById(long id) {
        return jdbi.withHandle(handle -> handle.createQuery(sql("usuarios/buscar_por_id"))
                .bind("id", id)
                .map(PostgresUserRepository::mapUser)
                .findOne());
    }

    @Override
    public List<User> findAll() {
        return jdbi.withHandle(handle -> handle.createQuery(sql("usuarios/buscar_todos"))
                .map(PostgresUserRepository::mapUser)
                .list());
    }

    @Override
    public int count() {
        return jdbi.withHandle(handle -> handle.createQuery(sql("usuarios/contar"))
                .mapTo(Integer.class)
                .one());
    }

    @Override
    public boolean existsByUsername(String username, Long excludeId) {
        return jdbi.withHandle(handle -> handle.createQuery(sql("usuarios/existe_nombre_usuario"))
                .bind("username", username)
                .bind("excludeId", excludeId)
                .mapTo(Boolean.class)
                .one());
    }

    @Override
    public int countActiveAdmins() {
        return jdbi.withHandle(handle -> handle.createQuery(sql("usuarios/contar_administradores_activos"))
                .mapTo(Integer.class)
                .one());
    }

    @Override
    public User insert(User user, String passwordHash) {
        long id = jdbi.withHandle(handle -> handle.createUpdate(sql("usuarios/insertar"))
                .bind("nombre", user.name())
                .bind("usuario", user.username())
                .bind("hash", passwordHash)
                .bind("rol", roleValue(user.role()))
                .bind("activo", user.active())
                .executeAndReturnGeneratedKeys("id")
                .mapTo(Long.class)
                .one());
        return new User(id, user.name(), user.username(), user.role(), user.active());
    }

    @Override
    public void update(User user) {
        int updated = jdbi.withHandle(handle -> handle.createUpdate(sql("usuarios/actualizar"))
                .bind("id", user.id())
                .bind("nombre", user.name())
                .bind("usuario", user.username())
                .bind("rol", roleValue(user.role()))
                .bind("activo", user.active())
                .execute());
        if (updated != 1) {
            throw new IllegalStateException("No existe el usuario " + user.id() + ".");
        }
    }

    @Override
    public void updatePasswordHash(long id, String passwordHash) {
        int updated = jdbi.withHandle(handle -> handle.createUpdate(sql("usuarios/actualizar_contrasena"))
                .bind("id", id)
                .bind("hash", passwordHash)
                .execute());
        if (updated != 1) {
            throw new IllegalStateException("No existe el usuario " + id + ".");
        }
    }

    @Override
    public boolean hasOperations(long id) {
        return jdbi.withHandle(handle -> handle.createQuery(sql("usuarios/tiene_cobros"))
                .bind("id", id)
                .mapTo(Boolean.class)
                .one());
    }

    @Override
    public void delete(long id) {
        jdbi.useHandle(handle -> handle.createUpdate(sql("usuarios/eliminar"))
                .bind("id", id)
                .execute());
    }

    private static String roleValue(Role role) {
        return role.name().toLowerCase(Locale.ROOT);
    }

    private static UserCredentials mapCredentials(ResultSet rs, StatementContext ctx) throws SQLException {
        return new UserCredentials(mapUser(rs, ctx), rs.getString("contrasena_hash"));
    }

    private static User mapUser(ResultSet rs, StatementContext ctx) throws SQLException {
        return new User(
                rs.getLong("id"),
                rs.getString("nombre"),
                rs.getString("nombre_usuario"),
                parseRole(rs.getString("rol")),
                rs.getBoolean("activo"));
    }

    private static Role parseRole(String role) {
        return Role.valueOf(role.toUpperCase(Locale.ROOT));
    }
}
