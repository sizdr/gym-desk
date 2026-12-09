package dev.gimnasio.sistemagimnasio.infrastructure.persistence;

import dev.gimnasio.sistemagimnasio.application.readmodel.MemberSort;
import dev.gimnasio.sistemagimnasio.application.readmodel.SearchMembersQuery;
import dev.gimnasio.sistemagimnasio.application.shared.Authorizer;
import dev.gimnasio.sistemagimnasio.application.usecase.members.MemberRow;
import dev.gimnasio.sistemagimnasio.application.usecase.members.MemberSearchResult;
import dev.gimnasio.sistemagimnasio.application.usecase.members.SearchMembers;
import dev.gimnasio.sistemagimnasio.domain.member.MemberStatus;
import dev.gimnasio.sistemagimnasio.domain.user.Role;
import dev.gimnasio.sistemagimnasio.domain.user.User;
import org.jdbi.v3.core.Jdbi;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/** La búsqueda de socios con PostgreSQL: el texto, el estado, el orden y el límite los resuelve la consulta. */
@Testcontainers(disabledWithoutDocker = true)
class MemberSearchTest {
    private final LocalDate today = LocalDate.now();
    private Jdbi jdbi;
    private SearchMembers search;
    private User admin;
    private long plan;
    private long method;
    private int next;

    @BeforeEach
    void setUp() {
        jdbi = TestDatabase.jdbi();
        TestDatabase.clean();
        jdbi.useHandle(handle -> handle.execute("INSERT INTO configuracion (nombre_gimnasio, dias_aviso, "
                + "dias_baja_automatica) VALUES ('Gym', 7, 30)"));
        PostgresUserRepository users = new PostgresUserRepository(jdbi);
        admin = users.insert(new User(null, "Ana Admin", "ana", Role.ADMINISTRADOR, true), "hash");
        plan = id("INSERT INTO plan_membresia (nombre, duracion_dias, precio) VALUES ('Mensual', 30, 450)");
        method = id("INSERT INTO metodo_pago (nombre) VALUES ('Tarjeta')");
        search = new SearchMembers(new PostgresMemberRepository(jdbi), new PostgresSettingsRepository(jdbi),
                new Authorizer(users), Clock.systemDefaultZone());

        member("Elena Sin", "elena_s@gym.mx", null);
        member("Daniel Baja", null, -40);
        member("Carla Vencida", null, -10);
        member("Álvaro Núñez", "alvaro@gym.mx", 20);
        member("Bruno Próximo", null, 3);
        member("Ximena Vencida", null, -2);
    }

    private long id(String insert) {
        return jdbi.withHandle(handle -> handle.createQuery(insert + " RETURNING id").mapTo(Long.class).one());
    }

    /** Un socio con una membresía que vence en {@code endFromToday} días (negativo: ya venció), y otra anterior. */
    private void member(String name, String email, Integer endFromToday) {
        long member = jdbi.withHandle(handle -> handle.createQuery("INSERT INTO socio (nombre, telefono, correo, "
                        + "fecha_alta) VALUES (?, ?, ?, ?) RETURNING id")
                .bind(0, name).bind(1, "551234567" + next).bind(2, email).bind(3, today.minusDays(200))
                .mapTo(Long.class).one());
        if (endFromToday != null) {
            for (LocalDate end : List.of(today.plusDays(endFromToday), today.plusDays(endFromToday - 60))) {
                long payment = id("INSERT INTO pago (folio, socio_id, usuario_id, metodo_pago_id, monto, tipo_cobro) VALUES ('"
                        + member + "-" + end + "', " + member + ", " + admin.id() + ", " + method + ", 450, 'primera')");
                id("INSERT INTO membresia (socio_id, plan_id, pago_id, fecha_inicio, fecha_vencimiento) VALUES ("
                        + member + ", " + plan + ", " + payment + ", '" + end.minusDays(30) + "', '" + end + "')");
            }
        }
        next++;
    }

    private static List<String> names(MemberSearchResult result) {
        return result.members().stream().map(MemberRow::fullName).toList();
    }

    @Test
    void sinFiltros_traeATodosPorVencimiento_conSuEstadoYSuPlan() {
        MemberSearchResult result = search.execute(admin, SearchMembersQuery.all());

        assertEquals(List.of("Bruno Próximo", "Álvaro Núñez", "Ximena Vencida", "Carla Vencida", "Daniel Baja",
                "Elena Sin"), names(result));
        assertEquals(6, result.totalMembers());
        assertEquals(6, result.matchCount());
        assertEquals(Map.of(MemberStatus.VIGENTE, 1, MemberStatus.POR_VENCER, 1, MemberStatus.VENCIDA, 2,
                MemberStatus.BAJA, 1, MemberStatus.SIN_MEMBRESIA, 1), result.countByStatus());
        assertEquals("Mensual", result.members().getFirst().planName());
        assertEquals(today.plusDays(3), result.members().getFirst().membershipEnd());
        assertNull(result.members().getLast().planName());
    }

    @ParameterizedTest
    @CsvSource({
            "ALVARO nun,   Álvaro Núñez",
            "próx,         Bruno Próximo",
            "PROX,         Bruno Próximo",
            "ELENA_S@,     Elena Sin",
            "55 1234-5671, Daniel Baja",
            "5671,         Daniel Baja"})
    void porTexto_sinMayusculasNiAcentos_correoOTelefono(String text, String expected) {
        assertEquals(List.of(expected), names(search.execute(admin, new SearchMembersQuery(text, null, null, null))));
    }

    /** Los comodines de LIKE se buscan tal cual, y con menos de 3 dígitos no se busca en el teléfono. */
    @ParameterizedTest
    @CsvSource({"%", "a_v", "55", "zzz"})
    void textoSinCoincidencias_noTraeANadie(String text) {
        MemberSearchResult result = search.execute(admin, new SearchMembersQuery(text, null, null, null));
        assertEquals(List.of(), result.members());
        assertEquals(0, result.matchCount());
        assertEquals(6, result.totalMembers());
    }

    @Test
    void porEstadoYNombre_conLimite_yElConteoEsAntesDelLimite() {
        MemberSearchResult result = search.execute(admin,
                new SearchMembersQuery("  ", MemberStatus.VENCIDA, MemberSort.NOMBRE, 1));
        assertEquals(List.of("Carla Vencida"), names(result));
        assertEquals(2, result.matchCount());

        assertEquals(List.of("Álvaro Núñez", "Bruno Próximo"), names(search.execute(admin,
                new SearchMembersQuery(null, null, MemberSort.NOMBRE, 2))), "los acentos no mandan al final");
    }
}
