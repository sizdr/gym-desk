package dev.gimnasio.sistemagimnasio.application.usecase.members;

import dev.gimnasio.sistemagimnasio.application.port.out.MemberRepository.Matches;
import dev.gimnasio.sistemagimnasio.application.port.out.MemberRepository;
import dev.gimnasio.sistemagimnasio.application.port.out.SettingsRepository;
import dev.gimnasio.sistemagimnasio.application.readmodel.SearchMembersQuery;
import dev.gimnasio.sistemagimnasio.application.shared.Authorizer;
import dev.gimnasio.sistemagimnasio.domain.member.MemberStatus;
import dev.gimnasio.sistemagimnasio.domain.user.Permission;
import dev.gimnasio.sistemagimnasio.domain.user.User;

import java.time.Clock;
import java.time.LocalDate;
import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;

/** Buscar, filtrar por estado y ordenar socios. Todo eso lo hace la base ({@link MemberRepository#search}). */
public final class SearchMembers {
    private final MemberRepository members;
    private final SettingsRepository settings;
    private final Authorizer authorizer;
    private final Clock clock;

    public SearchMembers(MemberRepository members, SettingsRepository settings, Authorizer authorizer, Clock clock) {
        this.members = Objects.requireNonNull(members, "members");
        this.settings = Objects.requireNonNull(settings, "settings");
        this.authorizer = Objects.requireNonNull(authorizer, "authorizer");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    public MemberSearchResult execute(User actor, SearchMembersQuery query) {
        authorizer.require(actor, Permission.VIEW_MEMBERS);
        LocalDate today = LocalDate.now(clock);

        Map<MemberStatus, Integer> counts = new EnumMap<>(MemberStatus.class);
        for (MemberStatus status : MemberStatus.values()) {
            counts.put(status, 0);
        }
        counts.putAll(members.countByStatus(today));
        int totalMembers = counts.values().stream().mapToInt(Integer::intValue).sum();

        Matches found = members.search(query, today);
        return new MemberSearchResult(MemberRows.of(found.members(), today, settings.get().autoDeactivationDays()),
                found.total(), totalMembers, counts);
    }
}
