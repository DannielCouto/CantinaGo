package pt.ua.cantinago.rentals;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** BR6: frees the bikes of reservations whose window has passed. */
@Component
public class ReservationExpiryJob {

    private static final Logger log = LoggerFactory.getLogger(ReservationExpiryJob.class);

    private final RentalService rentals;

    public ReservationExpiryJob(RentalService rentals) {
        this.rentals = rentals;
    }

    @Scheduled(fixedDelayString = "${cantinago.reservations.expiry-check:30000}")
    public void run() {
        int expired = rentals.expireReservations();
        if (expired > 0) {
            log.info("Expired {} reservations", expired);
        }
    }
}
