package dev.gimnasio.sistemagimnasio.application.usecase.plans;

import dev.gimnasio.sistemagimnasio.application.port.out.PlanRepository;
import dev.gimnasio.sistemagimnasio.domain.member.Plan;
import dev.gimnasio.sistemagimnasio.domain.member.PlanSavings;
import dev.gimnasio.sistemagimnasio.domain.shared.Money;

import java.util.LinkedHashMap;
import java.util.Map;

/** La referencia mensual (id y nombre) es opcional. */
public record PlanRow(
        long id,
        String name,
        int durationDays,
        Money price,
        boolean active,
        Long referenceMonthlyPlanId,
        String referenceMonthlyPlanName,
        SavingsView savings) {

    /** @param byId los planes por id, para encontrar su referencia mensual */
    static PlanRow of(Plan plan, Map<Long, Plan> byId) {
        Plan reference = plan.referenceMonthlyPlanId() == null ? null : byId.get(plan.referenceMonthlyPlanId());
        return new PlanRow(
                plan.id(),
                plan.name(),
                plan.durationDays(),
                plan.price(),
                plan.active(),
                plan.referenceMonthlyPlanId(),
                reference == null ? null : reference.name(),
                SavingsView.of(PlanSavings.of(plan.durationDays(), plan.price(), reference)));
    }

    /** La fila de un plan recién guardado, con su referencia leída de nuevo. */
    static PlanRow of(Plan plan, PlanRepository plans) {
        Map<Long, Plan> byId = new LinkedHashMap<>();
        if (plan.referenceMonthlyPlanId() != null) {
            plans.findById(plan.referenceMonthlyPlanId()).ifPresent(reference -> byId.put(reference.id(), reference));
        }
        return of(plan, byId);
    }
}
