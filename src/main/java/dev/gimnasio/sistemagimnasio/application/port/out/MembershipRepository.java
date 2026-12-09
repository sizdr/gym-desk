package dev.gimnasio.sistemagimnasio.application.port.out;

import dev.gimnasio.sistemagimnasio.domain.billing.ChargeKind;
import dev.gimnasio.sistemagimnasio.domain.member.MemberStatus;
import dev.gimnasio.sistemagimnasio.domain.member.Membership;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface MembershipRepository {
    /** Del inicio más antiguo al más reciente. */
    List<Membership> findByMember(long memberId);

    /** La vigencia de un socio en {@code date}; vacío si nunca ha pagado. */
    Optional<Standing> findStanding(long memberId, LocalDate date);

    /**
     * Lo que resulta de cobrarle al socio en {@code date}, con las mismas reglas que usa la base al guardar el cobro.
     *
     * @param planId null si aún no se elige
     * @param start  solo cuenta en el primer cobro del socio; null es {@code date}
     */
    ChargePeriod chargePeriod(long memberId, Long planId, LocalDate start, LocalDate date);

    /** La membresía que generó ese cobro; cada cobro genera una sola. */
    Optional<Membership> findByPayment(long paymentId);

    /**
     * La membresía de vencimiento más lejano y el estado que le da al socio. Se leen juntos para que un cobro
     * simultáneo no los deje contradictorios.
     */
    record Standing(Membership latest, MemberStatus status) {
    }

    /** @param end null sin plan */
    record ChargePeriod(ChargeKind kind, LocalDate start, LocalDate end) {
    }
}
