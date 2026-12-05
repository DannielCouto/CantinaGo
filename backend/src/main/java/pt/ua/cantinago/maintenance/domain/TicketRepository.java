package pt.ua.cantinago.maintenance.domain;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TicketRepository extends JpaRepository<Ticket, Long> {

    Optional<Ticket> findFirstByEbikeIdAndStatusNot(long ebikeId, TicketStatus status);

    /** At most one, enforced by a partial unique index. */
    default Optional<Ticket> findOpenByEbikeId(long ebikeId) {
        return findFirstByEbikeIdAndStatusNot(ebikeId, TicketStatus.CLOSED);
    }

    List<Ticket> findByStatusNotOrderBySlaDeadline(TicketStatus status);

    List<Ticket> findByTechnicianIdAndStatusOrderBySlaDeadline(long technicianId, TicketStatus status);

    /** US11.3: tickets closed in {@code [from, to)}. */
    List<Ticket> findByClosedAtGreaterThanEqualAndClosedAtLessThan(Instant from, Instant to);
}
