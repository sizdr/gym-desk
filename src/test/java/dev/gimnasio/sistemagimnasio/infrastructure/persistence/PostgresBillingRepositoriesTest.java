package dev.gimnasio.sistemagimnasio.infrastructure.persistence;

import dev.gimnasio.sistemagimnasio.application.port.out.MembershipPaymentRepository.NewCharge;
import dev.gimnasio.sistemagimnasio.application.port.out.MembershipPaymentRepository.RecordedPayment;
import dev.gimnasio.sistemagimnasio.domain.billing.ChargeKind;
import dev.gimnasio.sistemagimnasio.domain.billing.MembershipPayment;
import dev.gimnasio.sistemagimnasio.domain.member.Email;
import dev.gimnasio.sistemagimnasio.domain.member.Member;
import dev.gimnasio.sistemagimnasio.domain.member.Membership;
import dev.gimnasio.sistemagimnasio.domain.member.Phone;
import dev.gimnasio.sistemagimnasio.domain.payment.Folio;
import dev.gimnasio.sistemagimnasio.domain.shared.Money;
import org.jdbi.v3.core.Jdbi;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** Socios, membresías, cobros y folios: lo que guarda y lee el cobro de membresías. */
@Testcontainers(disabledWithoutDocker = true)
class PostgresBillingRepositoriesTest {
    private static final ZoneId ZONE = ZoneId.of("America/Mexico_City");

    private Jdbi jdbi;
    private PostgresMemberRepository members;
    private PostgresMembershipRepository memberships;
    private PostgresMembershipPaymentRepository payments;
    private long usuario;
    private long socio;
    private long plan;
    private long efectivo;

    @BeforeEach
    void setUp() {
        jdbi = TestDatabase.jdbi();
        TestDatabase.clean();
        members = new PostgresMemberRepository(jdbi);
        memberships = new PostgresMembershipRepository(jdbi);
        payments = new PostgresMembershipPaymentRepository(jdbi, ZONE);
        usuario = id("INSERT INTO usuario (nombre, nombre_usuario, contrasena_hash, rol) VALUES ('Ana', 'ana', 'h', 'caja')");
        socio = id("INSERT INTO socio (nombre, telefono, correo, fecha_alta) VALUES ('Luis Mora', '5512345678', 'luis@gym.mx', '2026-11-01')");
        plan = id("INSERT INTO plan_membresia (nombre, duracion_dias, precio) VALUES ('Mensual', 30, 450)");
        efectivo = id("INSERT INTO metodo_pago (nombre, es_efectivo) VALUES ('Efectivo', true)");
    }

    private long id(String insert) {
        return jdbi.withHandle(handle -> handle.createQuery(insert + " RETURNING id").mapTo(Long.class).one());
    }

    /** Un cobro de otro día: {@code register} siempre cobra hoy. */
    private MembershipPayment paid(String folio, LocalDateTime when, String received, ChargeKind kind, String operation) {
        Money cash = received == null ? null : Money.of(received);
        long id = jdbi.withHandle(handle -> handle.createQuery("""
                        INSERT INTO pago (folio, fecha_hora, socio_id, usuario_id, metodo_pago_id, monto,
                                          efectivo_recibido, tipo_cobro, operacion_id)
                        VALUES (:folio, :fecha, :socio, :usuario, :metodo, 450, :recibido,
                                CAST(:tipo AS tipo_cobro), :operacion)
                        RETURNING id""")
                .bind("folio", folio)
                .bind("fecha", when.atZone(ZONE).toOffsetDateTime())
                .bind("socio", socio)
                .bind("usuario", usuario)
                .bind("metodo", efectivo)
                .bind("recibido", cash == null ? null : cash.amount())
                .bind("tipo", kind.name().toLowerCase(Locale.ROOT))
                .bind("operacion", operation)
                .mapTo(Long.class)
                .one());
        return new MembershipPayment(id, new Folio(folio), when, socio, plan, efectivo, Money.of("450"), cash, usuario);
    }

    private Membership covered(long paymentId, LocalDate start, LocalDate end) {
        long id = id("INSERT INTO membresia (socio_id, plan_id, pago_id, fecha_inicio, fecha_vencimiento) VALUES ("
                + socio + ", " + plan + ", " + paymentId + ", '" + start + "', '" + end + "')");
        return new Membership(id, socio, plan, paymentId, start, end);
    }

    private void startSeries(int last) {
        jdbi.useHandle(handle -> {
            handle.execute("INSERT INTO configuracion (nombre_gimnasio) VALUES ('Gym')");
            handle.execute("INSERT INTO folio_secuencia (serie, prefijo, ultimo) VALUES ('COBRO', 'GYM-', ?)", last);
        });
    }

    private NewCharge charge(String operation) {
        return new NewCharge(socio, plan, efectivo, Money.of("500"), null, usuario, operation);
    }

    private String folioOf(long paymentId) {
        return payments.findById(paymentId).orElseThrow().payment().folio().value();
    }

    @Test
    void leeAlSocio_conTelefonoYCorreo() {
        assertEquals(Optional.of(new Member(socio, "Luis Mora", new Phone("5512345678"), new Email("luis@gym.mx"),
                LocalDate.of(2026, 11, 1))), members.findById(socio));
        assertEquals(Optional.empty(), members.findById(socio + 1));
    }

    @Test
    void guardaElCobroConSuTipo_yLoLeeConLaMismaHoraLocal() {
        LocalDateTime when = LocalDateTime.of(2026, 11, 12, 21, 45, 10);
        MembershipPayment saved = paid("GYM-0001", when, "500", ChargeKind.REACTIVACION, "op-1");
        covered(saved.id(), LocalDate.of(2026, 11, 12), LocalDate.of(2026, 12, 12));

        RecordedPayment read = payments.findById(saved.id()).orElseThrow();

        assertEquals(saved, read.payment());
        assertEquals(when, read.payment().dateTime());
        assertEquals(ChargeKind.REACTIVACION, read.kind());
        assertEquals(Optional.of(saved.id()), payments.findIdByOperationId("op-1"));
        assertEquals(Optional.empty(), payments.findIdByOperationId("op-2"));
        assertEquals(1, payments.count());
    }

    private long paidAt(String folio, LocalDateTime when) {
        MembershipPayment saved = paid(folio, when, null, ChargeKind.PRIMERA, "op-" + folio);
        covered(saved.id(), when.toLocalDate(), when.toLocalDate().plusDays(30));
        return saved.id();
    }

    @Test
    void totalesDeUnDia_conLosLimitesEnLaHoraLocal() {
        LocalDateTime dayStart = LocalDateTime.of(2026, 11, 12, 0, 0);
        paidAt("GYM-0001", dayStart.minusSeconds(1));
        paidAt("GYM-0002", dayStart);
        paidAt("GYM-0003", dayStart.plusHours(23).plusMinutes(59));
        paidAt("GYM-0004", dayStart.plusDays(1));

        RecordedTotals.check(payments.totalsBetween(dayStart, dayStart.plusDays(1)), 2, "900.00");
        RecordedTotals.check(payments.totalsBetween(dayStart.plusDays(5), dayStart.plusDays(6)), 0, "0");
    }

    /** Compara cuenta y suma sin depender de la escala del {@code BigDecimal}. */
    private static final class RecordedTotals {
        static void check(dev.gimnasio.sistemagimnasio.application.port.out.MembershipPaymentRepository.Totals totals,
                          int count, String amount) {
            assertEquals(count, totals.count());
            assertEquals(0, new java.math.BigDecimal(amount).compareTo(totals.amount().amount()), totals.toString());
        }
    }

    @Test
    void ultimosCobros_elMasRecientePrimero_hastaElLimite() {
        LocalDateTime nine = LocalDateTime.of(2026, 11, 12, 9, 0);
        long first = paidAt("GYM-0001", nine);
        long third = paidAt("GYM-0002", nine.plusHours(2));
        long second = paidAt("GYM-0003", nine.plusHours(1));

        assertEquals(java.util.List.of(third, second, first), payments.findRecentIds(8));
        assertEquals(java.util.List.of(third, second), payments.findRecentIds(2));
    }

    @Test
    void sinEfectivoRecibido_quedaVacio() {
        long saved = paidAt("GYM-0001", LocalDateTime.of(2026, 11, 12, 9, 0));

        assertEquals(null, payments.findById(saved).orElseThrow().payment().cashReceived());
    }

    @Test
    void membresias_porSocioEnOrden_yPorCobro() {
        MembershipPayment p1 = paid("GYM-0001", LocalDateTime.of(2026, 11, 1, 9, 0), null, ChargeKind.PRIMERA, "a");
        MembershipPayment p2 = paid("GYM-0002", LocalDateTime.of(2026, 11, 20, 9, 0), null,
                ChargeKind.RENOVACION_ANTICIPADA, "b");
        Membership second = covered(p2.id(), LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31));
        Membership first = covered(p1.id(), LocalDate.of(2026, 11, 1), LocalDate.of(2026, 12, 1));

        assertEquals(List.of(first, second), memberships.findByMember(socio));
        assertEquals(Optional.of(second), memberships.findByPayment(p2.id()));
        assertEquals(List.of(), memberships.findByMember(socio + 1));
    }

    @Test
    void cobrar_avanzaElFolio_conElPrefijoYAnchoDeLaSerie() {
        startSeries(41);

        assertEquals("GYM-0042", folioOf(payments.register(charge("op-1"))));
        assertEquals("GYM-0043", folioOf(payments.register(charge("op-2"))));
    }

    @Test
    void laMismaOperacion_devuelveElCobroOriginal_yNoCobraOtraVez() {
        startSeries(0);
        long original = payments.register(charge("op-1"));

        assertEquals(original, payments.register(charge("op-1")));
        assertEquals(1, payments.count());
        assertEquals(1, memberships.findByMember(socio).size());
    }

    @Test
    void siLaTransaccionSeDeshace_noQuedaNadaYElFolioNoSeGasta() {
        startSeries(0);
        JdbiTransactionRunner transactions = new JdbiTransactionRunner(jdbi);

        assertThrows(IllegalStateException.class, () -> transactions.run(() -> {
            payments.register(charge("op-1"));
            throw new IllegalStateException("falla el cobro");
        }));

        assertEquals(0, payments.count());
        assertEquals(List.of(), memberships.findByMember(socio));
        assertEquals("GYM-0001", folioOf(payments.register(charge("op-1"))));
    }
}
