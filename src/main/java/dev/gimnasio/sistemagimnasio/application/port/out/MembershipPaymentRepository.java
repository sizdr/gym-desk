package dev.gimnasio.sistemagimnasio.application.port.out;

import dev.gimnasio.sistemagimnasio.domain.billing.ChargeKind;
import dev.gimnasio.sistemagimnasio.domain.billing.MembershipPayment;
import dev.gimnasio.sistemagimnasio.domain.shared.Money;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface MembershipPaymentRepository {
    /** Cobros registrados. */
    int count();

    /**
     * Cobra en una sola operación: toma el siguiente folio y guarda el pago con su membresía. El precio, el tipo de
     * cobro y las fechas salen de los datos guardados, no de quien llama.
     *
     * @return el id del pago; si {@code operationId} ya se había registrado, el de ese cobro
     */
    long register(NewCharge charge);

    Optional<RecordedPayment> findById(long id);

    /** El id del cobro que ya se registró con esa operación, si existe. */
    Optional<Long> findIdByOperationId(String operationId);

    /** Los ids de los últimos {@code limit} cobros, el más reciente primero. */
    List<Long> findRecentIds(int limit);

    /** Cuántos cobros hubo de {@code from} (incluido) a {@code to} (excluido) y cuánto sumaron. */
    Totals totalsBetween(LocalDateTime from, LocalDateTime to);

    /**
     * @param cashReceived null si no fue en efectivo
     * @param start        solo cuenta en el primer cobro del socio; null es hoy
     * @param operationId  el que generó la UI al abrir el formulario; no se repite entre cobros
     */
    record NewCharge(long memberId, long planId, long paymentMethodId, Money cashReceived, LocalDate start,
                     long userId, String operationId) {
    }

    record Totals(int count, Money amount) {
    }

    /** Un cobro guardado con el tipo que tuvo al registrarse. */
    record RecordedPayment(MembershipPayment payment, ChargeKind kind) {
    }
}
