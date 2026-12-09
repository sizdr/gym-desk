package dev.gimnasio.sistemagimnasio.infrastructure.persistence;

import dev.gimnasio.sistemagimnasio.application.readmodel.PaymentRow;
import dev.gimnasio.sistemagimnasio.application.shared.Authorizer;
import dev.gimnasio.sistemagimnasio.application.usecase.billing.ChargeMembership;
import dev.gimnasio.sistemagimnasio.application.usecase.billing.ChargeMembershipCommand;
import dev.gimnasio.sistemagimnasio.application.usecase.billing.ChargeMembershipResult;
import dev.gimnasio.sistemagimnasio.application.usecase.billing.ChargePreview;
import dev.gimnasio.sistemagimnasio.application.usecase.billing.PreviewMembershipCharge;
import dev.gimnasio.sistemagimnasio.domain.billing.ChargeKind;
import dev.gimnasio.sistemagimnasio.domain.shared.Money;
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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Las reglas del cobro ({@code fn_calcular_cobro}) y que {@code sp_registrar_cobro} guarde lo mismo que anuncia la
 * vista previa: tipo de cobro, periodo, total y cambio.
 */
@Testcontainers(disabledWithoutDocker = true)
class ChargeProcedureTest {
    private final LocalDate today = LocalDate.now();
    private Jdbi jdbi;
    private User cashier;
    private long member;
    private long plan;
    private long cash;
    private long card;
    private PreviewMembershipCharge preview;
    private ChargeMembership charge;

    @BeforeEach
    void setUp() {
        jdbi = TestDatabase.jdbi();
        TestDatabase.clean();
        jdbi.useHandle(handle -> {
            handle.execute("INSERT INTO configuracion (nombre_gimnasio, dias_aviso, dias_baja_automatica) VALUES ('Gym', 7, 30)");
            handle.execute("INSERT INTO folio_secuencia (serie, prefijo) VALUES ('COBRO', 'GYM-')");
        });
        PostgresUserRepository users = new PostgresUserRepository(jdbi);
        cashier = users.insert(new User(null, "Lucía Pérez", "lucia", Role.CAJA, true), "hash");
        member = id("INSERT INTO socio (nombre, telefono, fecha_alta) VALUES ('Ana López', '5512345678', '"
                + today.minusDays(200) + "')");
        plan = id("INSERT INTO plan_membresia (nombre, duracion_dias, precio) VALUES ('Trimestral', 90, 1200)");
        cash = id("INSERT INTO metodo_pago (nombre, es_efectivo) VALUES ('Efectivo', true)");
        card = id("INSERT INTO metodo_pago (nombre, es_efectivo) VALUES ('Tarjeta', false)");

        var members = new PostgresMemberRepository(jdbi);
        var memberships = new PostgresMembershipRepository(jdbi);
        var plans = new PostgresPlanRepository(jdbi);
        var methods = new PostgresPaymentMethodRepository(jdbi);
        var settings = new PostgresSettingsRepository(jdbi);
        var authorizer = new Authorizer(users);
        Clock clock = Clock.systemDefaultZone();
        preview = new PreviewMembershipCharge(members, memberships, plans, methods, settings, authorizer, clock);
        charge = new ChargeMembership(members, memberships, plans, methods, settings,
                new PostgresMembershipPaymentRepository(jdbi), users, new JdbiTransactionRunner(jdbi), authorizer, clock);
    }

    private long id(String insert) {
        return jdbi.withHandle(handle -> handle.createQuery(insert + " RETURNING id").mapTo(Long.class).one());
    }

    /** Último vencimiento (vacío = nunca ha pagado) e inicio de la nueva vigencia, en días respecto a hoy. */
    @ParameterizedTest
    @CsvSource({
            ",    PRIMERA,               0",
            "20,  RENOVACION_ANTICIPADA, 20",
            "3,   RENOVACION_ANTICIPADA, 3",
            "0,   RENOVACION_ANTICIPADA, 0",
            "-1,  RENOVACION_VENCIDA,    0",
            "-29, RENOVACION_VENCIDA,    0",
            "-30, REACTIVACION,          0",
            "-90, REACTIVACION,          0"})
    void elTipoYElPeriodo_dependenDelUltimoVencimiento(Integer endFromToday, ChargeKind kind, int startFromToday) {
        if (endFromToday != null) {
            LocalDate end = today.plusDays(endFromToday);
            long payment = id("INSERT INTO pago (folio, socio_id, usuario_id, metodo_pago_id, monto, tipo_cobro) VALUES ('ANT-1', "
                    + member + ", " + cashier.id() + ", " + card + ", 1200, 'primera')");
            id("INSERT INTO membresia (socio_id, plan_id, pago_id, fecha_inicio, fecha_vencimiento) VALUES ("
                    + member + ", " + plan + ", " + payment + ", '" + end.minusDays(90) + "', '" + end + "')");
        }
        LocalDate ignored = endFromToday == null ? null : today.plusDays(50);

        PaymentRow saved = assertSameAsPreview(
                new ChargeMembershipCommand("op-1", member, plan, cash, Money.of("1500"), ignored));

        assertEquals(kind, saved.kind());
        assertEquals(today.plusDays(startFromToday), saved.start());
        assertEquals(today.plusDays(startFromToday + 90), saved.end());
    }

    @Test
    void renovarVariasVecesPorAdelantado_noPierdeNingunDia() {
        for (int i = 0; i < 3; i++) {
            PaymentRow saved = assertSameAsPreview(
                    new ChargeMembershipCommand("op-" + i, member, plan, card, null, null));
            assertEquals(today.plusDays(90L * i), saved.start());
        }
    }

    @Test
    void sinPlan_laVistaPreviaDaElInicioSinVencimiento() {
        ChargePreview announced = preview.execute(cashier, new ChargeMembershipCommand(null, member, null, null, null, null));
        assertEquals(today, announced.newStart());
        assertNull(announced.newEnd());
    }

    @Test
    void enLaPrimera_seRespetaElInicioElegido() {
        assertEquals(today.plusDays(5), assertSameAsPreview(
                new ChargeMembershipCommand("op-1", member, plan, card, null, today.plusDays(5))).start());
    }

    @Test
    void conTarjeta_elEfectivoEscritoSeIgnora() {
        assertSameAsPreview(new ChargeMembershipCommand("op-1", member, plan, card, Money.of("1500"), null));
    }

    private PaymentRow assertSameAsPreview(ChargeMembershipCommand command) {
        ChargePreview announced = preview.execute(cashier, command);
        assertTrue(announced.ready(), announced.errors()::toString);

        ChargeMembershipResult saved = charge.execute(cashier, command);

        assertEquals(announced.kind(), saved.payment().kind());
        assertEquals(announced.newStart(), saved.payment().start());
        assertEquals(announced.newEnd(), saved.payment().end());
        assertEquals(announced.total(), saved.payment().amount());
        assertEquals(announced.cashReceived(), saved.cashReceived());
        assertEquals(announced.change(), saved.change());
        assertEquals(today, saved.payment().dateTime().toLocalDate());
        return saved.payment();
    }
}
