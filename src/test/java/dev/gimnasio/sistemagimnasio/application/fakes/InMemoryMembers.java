package dev.gimnasio.sistemagimnasio.application.fakes;

import dev.gimnasio.sistemagimnasio.application.port.out.MemberRepository;
import dev.gimnasio.sistemagimnasio.application.port.out.MembershipRepository.Standing;
import dev.gimnasio.sistemagimnasio.application.readmodel.MemberSort;
import dev.gimnasio.sistemagimnasio.application.readmodel.SearchMembersQuery;
import dev.gimnasio.sistemagimnasio.domain.member.Member;
import dev.gimnasio.sistemagimnasio.domain.member.MemberStatus;
import dev.gimnasio.sistemagimnasio.domain.member.Phone;
import dev.gimnasio.sistemagimnasio.domain.member.Plan;

import java.text.Normalizer;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

/** Busca con las mismas reglas que {@code sql/aplicacion/socios/buscar.sql}, que prueba {@code MemberSearchTest}. */
public final class InMemoryMembers implements MemberRepository {
    private final Map<Long, Member> byId = new LinkedHashMap<>();
    private long nextId = 1;
    public final TransactionGuard guard = new TransactionGuard();
    private final InMemoryMemberships memberships;
    private final InMemoryPlans plans;

    /** Para pruebas que no buscan socios. */
    public InMemoryMembers() {
        this(null, null);
    }

    public InMemoryMembers(InMemoryMemberships memberships, InMemoryPlans plans) {
        this.memberships = memberships;
        this.plans = plans;
    }

    public Member add(String fullName, LocalDate joinDate) {
        Member member = new Member(nextId, fullName, new Phone(String.format("55%08d", nextId)), null, joinDate);
        byId.put(nextId++, member);
        return member;
    }

    @Override
    public Optional<Member> findById(long id) {
        guard.check("findById");
        return Optional.ofNullable(byId.get(id));
    }

    private final java.util.Set<Long> paid = new java.util.HashSet<>();
    public int writes;

    /** Simula que el socio ya tiene cobros. */
    public void markPaid(long id) {
        paid.add(id);
    }

    public Member get(long id) {
        return byId.get(id);
    }

    public List<Member> findAll() {
        return List.copyOf(byId.values());
    }

    @Override
    public Matches search(SearchMembersQuery query, LocalDate date) {
        guard.check("search");
        String text = query.text() == null ? "" : query.text().strip();
        List<Match> found = byId.values().stream()
                .map(member -> match(member, date))
                .filter(match -> query.status() == null || status(match) == query.status())
                .filter(match -> matches(match.member(), text))
                .sorted(query.sort() == MemberSort.NOMBRE ? BY_NAME : byEnd(date).thenComparing(BY_NAME))
                .toList();
        int limit = query.limit() == null ? found.size() : Math.min(query.limit(), found.size());
        return new Matches(found.subList(0, limit), found.size());
    }

    @Override
    public Map<MemberStatus, Integer> countByStatus(LocalDate date) {
        guard.check("countByStatus");
        return byId.values().stream()
                .collect(Collectors.toMap(member -> status(match(member, date)), member -> 1, Integer::sum));
    }

    private Match match(Member member, LocalDate date) {
        Standing standing = memberships.findStanding(member.id(), date).orElse(null);
        return new Match(member, standing, standing == null ? null
                : plans.findById(standing.latest().planId()).map(Plan::name).orElse(null));
    }

    private static MemberStatus status(Match match) {
        return match.standing() == null ? MemberStatus.SIN_MEMBRESIA : match.standing().status();
    }

    private static boolean matches(Member member, String text) {
        String digits = text.replaceAll("[ -]", "");
        return normalize(member.fullName()).contains(normalize(text))
                || member.email() != null && member.email().value().contains(text.toLowerCase(Locale.ROOT))
                || digits.matches("[0-9]{3,}") && member.phone().value().contains(digits);
    }

    private static final Comparator<Match> BY_NAME = Comparator.comparing(match -> normalize(match.member().fullName()));

    /** Cubiertos del vencimiento más próximo, vencidos del más reciente y, al final, sin membresía. */
    private static Comparator<Match> byEnd(LocalDate date) {
        return Comparator.comparingLong(match -> {
            if (match.standing() == null) {
                return Long.MAX_VALUE;
            }
            long days = ChronoUnit.DAYS.between(date, match.standing().latest().end());
            return days >= 0 ? days : 1_000_000 - days;
        });
    }

    private static String normalize(String value) {
        return Normalizer.normalize(value, Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT);
    }

    @Override
    public Optional<String> nameWithEmail(String email, Long excludeId) {
        guard.check("nameWithEmail");
        return byId.values().stream()
                .filter(m -> m.email() != null && m.email().value().equalsIgnoreCase(email)
                        && !java.util.Objects.equals(m.id(), excludeId))
                .map(Member::fullName).findFirst();
    }

    @Override
    public Member insert(Member member) {
        guard.check("insert");
        writes++;
        Member saved = new Member(nextId++, member.fullName(), member.phone(), member.email(), member.joinDate());
        byId.put(saved.id(), saved);
        return saved;
    }

    @Override
    public void update(Member member) {
        guard.check("update");
        if (!byId.containsKey(member.id())) {
            throw new IllegalStateException("No existe el socio " + member.id());
        }
        writes++;
        byId.put(member.id(), member);
    }

    @Override
    public boolean hasPayments(long id) {
        guard.check("hasPayments");
        return paid.contains(id);
    }

    @Override
    public void delete(long id) {
        guard.check("delete");
        writes++;
        byId.remove(id);
    }
}
