package dev.gimnasio.sistemagimnasio.application.fakes;

import dev.gimnasio.sistemagimnasio.application.port.out.MembershipPaymentRepository;
import dev.gimnasio.sistemagimnasio.application.port.out.MembershipRepository.ChargePeriod;
import dev.gimnasio.sistemagimnasio.domain.billing.MembershipPayment;
import dev.gimnasio.sistemagimnasio.domain.member.Membership;
import dev.gimnasio.sistemagimnasio.domain.member.Plan;
import dev.gimnasio.sistemagimnasio.domain.payment.FolioSeries;
import dev.gimnasio.sistemagimnasio.domain.shared.Money;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Imita a {@code sp_registrar_cobro}, que prueba {@code ChargeProcedureTest}. */
public final class InMemoryMembershipPayments implements MembershipPaymentRepository {
    /** Cobros que «ya existían» sin guardarse aquí, para probar el bloqueo de moneda. */
    public int count;
    private final Map<Long, RecordedPayment> byId = new LinkedHashMap<>();
    private final Map<String, Long> byOperation = new HashMap<>();
    private long nextId = 1;
    public final TransactionGuard guard = new TransactionGuard();
    private final InMemoryPlans plans;
    private final InMemoryPaymentMethods methods;
    private final InMemoryMemberships memberships;
    private final InMemoryFolioSeries folios;
    private final Clock clock;

    /** Para pruebas que solo leen o cuentan cobros. */
    public InMemoryMembershipPayments() {
        this(null, null, null, null, null);
    }

    public InMemoryMembershipPayments(InMemoryPlans plans, InMemoryPaymentMethods methods,
                                      InMemoryMemberships memberships, InMemoryFolioSeries folios, Clock clock) {
        this.plans = plans;
        this.methods = methods;
        this.memberships = memberships;
        this.folios = folios;
        this.clock = clock;
    }

    @Override
    public int count() {
        guard.check("count");
        return count + byId.size();
    }

    @Override
    public long register(NewCharge charge) {
        guard.check("register");
        if (byOperation.containsKey(charge.operationId())) {
            return byOperation.get(charge.operationId());
        }
        LocalDateTime now = LocalDateTime.now(clock);
        Plan plan = plans.findById(charge.planId()).orElseThrow();
        ChargePeriod period = memberships.chargePeriod(charge.memberId(), plan.id(), charge.start(), now.toLocalDate());

        MembershipPayment payment = MembershipPayment.charge(folios.next(FolioSeries.MEMBERSHIP_PAYMENTS), now,
                charge.memberId(), plan, methods.findById(charge.paymentMethodId()).orElseThrow(),
                charge.cashReceived(), charge.userId());
        MembershipPayment saved = new MembershipPayment(nextId++, payment.folio(), payment.dateTime(),
                payment.memberId(), payment.planId(), payment.paymentMethodId(), payment.amount(),
                payment.cashReceived(), payment.userId());
        byId.put(saved.id(), new RecordedPayment(saved, period.kind()));
        byOperation.put(charge.operationId(), saved.id());
        memberships.insert(Membership.begin(charge.memberId(), plan, saved.id(), period.start()));
        return saved.id();
    }

    @Override
    public Optional<RecordedPayment> findById(long id) {
        guard.check("findById");
        return Optional.ofNullable(byId.get(id));
    }

    @Override
    public Optional<Long> findIdByOperationId(String operationId) {
        guard.check("findIdByOperationId");
        return Optional.ofNullable(byOperation.get(operationId));
    }

    @Override
    public List<Long> findRecentIds(int limit) {
        guard.check("findRecentIds");
        return byId.values().stream()
                .map(RecordedPayment::payment)
                .sorted(Comparator.comparing(MembershipPayment::dateTime).thenComparing(MembershipPayment::id)
                        .reversed())
                .limit(limit)
                .map(MembershipPayment::id)
                .toList();
    }

    @Override
    public Totals totalsBetween(LocalDateTime from, LocalDateTime to) {
        guard.check("totalsBetween");
        List<MembershipPayment> inRange = byId.values().stream()
                .map(RecordedPayment::payment)
                .filter(p -> !p.dateTime().isBefore(from) && p.dateTime().isBefore(to))
                .toList();
        return new Totals(inRange.size(), inRange.stream().map(MembershipPayment::amount)
                .reduce(Money.ZERO, Money::plus));
    }

    public RecordedPayment get(long id) {
        return byId.get(id);
    }

    public int stored() {
        return byId.size();
    }
}
