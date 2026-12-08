package dev.gimnasio.sistemagimnasio.application.usecase.members;

import dev.gimnasio.sistemagimnasio.application.port.out.MemberRepository.Match;
import dev.gimnasio.sistemagimnasio.application.port.out.MembershipRepository;
import dev.gimnasio.sistemagimnasio.application.port.out.MembershipRepository.Standing;
import dev.gimnasio.sistemagimnasio.application.port.out.PlanRepository;
import dev.gimnasio.sistemagimnasio.application.port.out.SettingsRepository;
import dev.gimnasio.sistemagimnasio.domain.member.Member;
import dev.gimnasio.sistemagimnasio.domain.member.MemberStatus;
import dev.gimnasio.sistemagimnasio.domain.member.Plan;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;

/** Arma {@link MemberRow} con el estado que da la base; aquí no se calcula. */
public final class MemberRows {
    private MemberRows() {
    }

    /** Las filas de una búsqueda, en el mismo orden. */
    public static List<MemberRow> of(List<Match> found, LocalDate today, int autoDeactivationDays) {
        return found.stream()
                .map(match -> of(match.member(), match.standing(), match.planName(), today, autoDeactivationDays))
                .toList();
    }

    /** La fila del socio con su estado de hoy, leyendo su vigencia y su plan. */
    static MemberRow of(Member member, MembershipRepository memberships, PlanRepository plans,
                        SettingsRepository settings, LocalDate today) {
        Standing standing = memberships.findStanding(member.id(), today).orElse(null);
        String planName = standing == null ? null
                : plans.findById(standing.latest().planId()).map(Plan::name).orElse(null);
        return of(member, standing, planName, today, settings.get().autoDeactivationDays());
    }

    /**
     * @param standing su vigencia en {@code today}, o null si nunca ha pagado
     * @param planName el plan de su última membresía, o null
     */
    public static MemberRow of(Member member, Standing standing, String planName, LocalDate today,
                               int autoDeactivationDays) {
        MemberStatus status = standing == null ? MemberStatus.SIN_MEMBRESIA : standing.status();
        LocalDate end = standing == null ? null : standing.latest().end();
        boolean covered = status == MemberStatus.VIGENTE || status == MemberStatus.POR_VENCER;
        boolean overdue = status == MemberStatus.VENCIDA || status == MemberStatus.BAJA;
        return new MemberRow(
                member.id(),
                member.fullName(),
                member.phone().value(),
                member.email() == null ? null : member.email().value(),
                status,
                planName,
                end,
                covered ? (int) ChronoUnit.DAYS.between(today, end) : null,
                overdue ? (int) ChronoUnit.DAYS.between(end, today) : null,
                status == MemberStatus.VENCIDA ? end.plusDays(autoDeactivationDays) : null,
                status == MemberStatus.BAJA ? end : null,
                member.joinDate());
    }
}
