package dev.gimnasio.sistemagimnasio.application.fakes;

import dev.gimnasio.sistemagimnasio.application.port.out.MembershipRepository;
import dev.gimnasio.sistemagimnasio.domain.billing.ChargeKind;
import dev.gimnasio.sistemagimnasio.domain.member.Membership;
import dev.gimnasio.sistemagimnasio.domain.member.MembershipRules;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * El estado sale de {@link MembershipRules}; {@code FnEstadoSocioTest} comprueba que la base da el mismo. El periodo de
 * un cobro imita a {@code fn_calcular_cobro}, que prueba {@code ChargeProcedureTest}.
 */
public final class InMemoryMemberships implements MembershipRepository {
    private final InMemorySettings settings;
    private final InMemoryPlans plans;
    private final List<Membership> all = new ArrayList<>();
    private long nextId = 1;
    public final TransactionGuard guard = new TransactionGuard();

    public InMemoryMemberships(InMemorySettings settings, InMemoryPlans plans) {
        this.settings = settings;
        this.plans = plans;
    }

    /** Una membresía anterior, con un pago ficticio. */
    public Membership add(long memberId, long planId, LocalDate start, LocalDate end) {
        Membership membership = new Membership(nextId, memberId, planId, 1000 + nextId, start, end);
        nextId++;
        all.add(membership);
        return membership;
    }

    @Override
    public List<Membership> findByMember(long memberId) {
        guard.check("findByMember");
        return all.stream()
                .filter(m -> m.memberId() == memberId)
                .sorted(Comparator.comparing(Membership::start).thenComparing(Membership::id))
                .toList();
    }

    @Override
    public Optional<Standing> findStanding(long memberId, LocalDate date) {
        guard.check("findStanding");
        return MembershipRules.latest(all.stream().filter(m -> m.memberId() == memberId).toList())
                .map(latest -> new Standing(latest, MembershipRules.statusOf(latest, date,
                        settings.settings.warningDays(), settings.settings.autoDeactivationDays())));
    }

    @Override
    public ChargePeriod chargePeriod(long memberId, Long planId, LocalDate start, LocalDate date) {
        Standing standing = findStanding(memberId, date).orElse(null);
        ChargeKind kind = standing == null ? ChargeKind.PRIMERA : switch (standing.status()) {
            case SIN_MEMBRESIA -> ChargeKind.PRIMERA;
            case VIGENTE, POR_VENCER -> ChargeKind.RENOVACION_ANTICIPADA;
            case VENCIDA -> ChargeKind.RENOVACION_VENCIDA;
            case BAJA -> ChargeKind.REACTIVACION;
        };
        LocalDate begins = switch (kind) {
            case PRIMERA -> start == null ? date : start;
            case RENOVACION_ANTICIPADA -> standing.latest().end();
            case RENOVACION_VENCIDA, REACTIVACION -> date;
        };
        return new ChargePeriod(kind, begins, planId == null ? null
                : begins.plusDays(plans.findById(planId).orElseThrow().durationDays()));
    }

    @Override
    public Optional<Membership> findByPayment(long paymentId) {
        guard.check("findByPayment");
        return all.stream().filter(m -> m.paymentId() == paymentId).findFirst();
    }

    public Membership insert(Membership membership) {
        guard.check("insert");
        Membership saved = new Membership(nextId++, membership.memberId(), membership.planId(), membership.paymentId(),
                membership.start(), membership.end());
        all.add(saved);
        return saved;
    }

    public List<Membership> all() {
        return List.copyOf(all);
    }
}
