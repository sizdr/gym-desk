package dev.gimnasio.sistemagimnasio.application.usecase.plans;

import dev.gimnasio.sistemagimnasio.application.port.out.PlanRepository;
import dev.gimnasio.sistemagimnasio.application.shared.Authorizer;
import dev.gimnasio.sistemagimnasio.domain.member.Plan;
import dev.gimnasio.sistemagimnasio.domain.user.Permission;
import dev.gimnasio.sistemagimnasio.domain.user.User;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

public final class ListPlans {
    private final PlanRepository plans;
    private final Authorizer authorizer;

    public ListPlans(PlanRepository plans, Authorizer authorizer) {
        this.plans = Objects.requireNonNull(plans, "plans");
        this.authorizer = Objects.requireNonNull(authorizer, "authorizer");
    }

    /** En el orden del repositorio: primero los activos; en cada grupo, por duración y luego por nombre. */
    public List<PlanRow> execute(User actor) {
        authorizer.require(actor, Permission.MANAGE_PLANS);
        List<Plan> all = plans.findAll();
        Map<Long, Plan> byId = all.stream().collect(Collectors.toMap(Plan::id, Function.identity()));
        return all.stream().map(plan -> PlanRow.of(plan, byId)).toList();
    }
}
