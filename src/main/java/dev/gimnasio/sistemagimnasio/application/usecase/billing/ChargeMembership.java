package dev.gimnasio.sistemagimnasio.application.usecase.billing;

import dev.gimnasio.sistemagimnasio.application.port.out.MemberRepository;
import dev.gimnasio.sistemagimnasio.application.port.out.MembershipPaymentRepository;
import dev.gimnasio.sistemagimnasio.application.port.out.MembershipPaymentRepository.NewCharge;
import dev.gimnasio.sistemagimnasio.application.port.out.MembershipRepository;
import dev.gimnasio.sistemagimnasio.application.port.out.PaymentMethodRepository;
import dev.gimnasio.sistemagimnasio.application.port.out.PlanRepository;
import dev.gimnasio.sistemagimnasio.application.port.out.SettingsRepository;
import dev.gimnasio.sistemagimnasio.application.port.out.TransactionRunner;
import dev.gimnasio.sistemagimnasio.application.port.out.UserRepository;
import dev.gimnasio.sistemagimnasio.application.shared.Authorizer;
import dev.gimnasio.sistemagimnasio.application.shared.NotFoundException;
import dev.gimnasio.sistemagimnasio.application.shared.ValidationException;
import dev.gimnasio.sistemagimnasio.domain.user.Permission;
import dev.gimnasio.sistemagimnasio.domain.user.User;

import java.time.Clock;
import java.time.LocalDate;
import java.util.Objects;
import java.util.Optional;

/**
 * Cobra una membresía. Aquí se revisan el permiso y todos los datos del formulario; el folio, el pago y la membresía
 * los guarda {@link MembershipPaymentRepository#register} en la misma transacción: si algo falla no queda nada a
 * medias ni se pierde el número de folio. Con un {@code operationId} ya registrado devuelve el
 * cobro original con {@code repeated = true} en lugar de cobrar otra vez.
 */
public final class ChargeMembership {
    static final String OPERATION_REQUIRED = "Falta el identificador de la operación; vuelve a abrir el formulario.";

    private final ChargeDraft.Sources sources;
    private final MembershipPaymentRepository payments;
    private final PaymentReader reader;
    private final TransactionRunner transactions;
    private final Authorizer authorizer;
    private final Clock clock;

    public ChargeMembership(MemberRepository members, MembershipRepository memberships, PlanRepository plans,
                            PaymentMethodRepository methods, SettingsRepository settings,
                            MembershipPaymentRepository payments, UserRepository users,
                            TransactionRunner transactions, Authorizer authorizer, Clock clock) {
        this.sources = new ChargeDraft.Sources(members, memberships, plans, methods, settings);
        this.payments = Objects.requireNonNull(payments, "payments");
        this.reader = new PaymentReader(payments, memberships, members, plans, methods, users);
        this.transactions = Objects.requireNonNull(transactions, "transactions");
        this.authorizer = Objects.requireNonNull(authorizer, "authorizer");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    public ChargeMembershipResult execute(User actor, ChargeMembershipCommand command) {
        return transactions.inTransaction(() -> {
            User actingUser = authorizer.require(actor, Permission.CHARGE_MEMBERSHIP);
            String operationId = command.operationId() == null ? "" : command.operationId().strip();
            if (operationId.isEmpty()) {
                throw ValidationException.of("operationId", OPERATION_REQUIRED);
            }
            Optional<Long> previous = payments.findIdByOperationId(operationId);
            if (previous.isPresent()) {
                return result(previous.get(), true);
            }

            ChargeDraft draft = ChargeDraft.evaluate(command, LocalDate.now(clock), sources);
            if (draft.memberMissing()) {
                throw new NotFoundException(ChargeDraft.MEMBER_NOT_FOUND);
            }
            if (!draft.errors().isEmpty()) {
                throw new ValidationException(draft.errors());
            }

            long paymentId = payments.register(new NewCharge(draft.member().id(), draft.plan().id(),
                    draft.method().id(), draft.cashReceived(), command.start(), actingUser.id(), operationId));
            return result(paymentId, false);
        });
    }

    private ChargeMembershipResult result(long paymentId, boolean repeated) {
        PaymentReader.View view = reader.read(paymentId)
                .orElseThrow(() -> new IllegalStateException("No se encontró el cobro " + paymentId + "."));
        return new ChargeMembershipResult(view.row(), view.durationDays(), view.cashReceived(), view.change(),
                repeated);
    }
}
