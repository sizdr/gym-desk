package dev.gimnasio.sistemagimnasio.application.port.out;

import dev.gimnasio.sistemagimnasio.application.port.out.MembershipRepository.Standing;
import dev.gimnasio.sistemagimnasio.application.readmodel.SearchMembersQuery;
import dev.gimnasio.sistemagimnasio.domain.member.Member;
import dev.gimnasio.sistemagimnasio.domain.member.MemberStatus;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Los socios: su catálogo (alta, consulta, edición y borrado) y lo que necesita el cobro. */
public interface MemberRepository {
    Optional<Member> findById(long id);

    /** Los socios que pide {@code query}, ya filtrados, ordenados y limitados, con su vigencia en {@code date}. */
    Matches search(SearchMembersQuery query, LocalDate date);

    /** Cuántos socios hay en cada estado en {@code date}; los estados sin socios no vienen. */
    Map<MemberStatus, Integer> countByStatus(LocalDate date);

    /** El nombre del socio que ya usa ese correo (sin distinguir mayúsculas); {@code excludeId} no cuenta. */
    Optional<String> nameWithEmail(String email, Long excludeId);

    /** @return el mismo socio con el id asignado */
    Member insert(Member member);

    /** Nombre, teléfono, correo y fecha de alta. Lanza {@code IllegalStateException} si el id no existe. */
    void update(Member member);

    /** {@code true} si ya tiene cobros: entonces no se puede borrar. */
    boolean hasPayments(long id);

    void delete(long id);

    /** @param total cuántos coinciden, antes de aplicar el límite */
    record Matches(List<Match> members, int total) {
    }

    /** {@code standing} y {@code planName} (el plan de su última membresía) son null si nunca ha pagado. */
    record Match(Member member, Standing standing, String planName) {
    }
}
