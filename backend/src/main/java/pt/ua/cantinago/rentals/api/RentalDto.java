package pt.ua.cantinago.rentals.api;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import pt.ua.cantinago.payments.domain.Charge;
import pt.ua.cantinago.payments.domain.ChargeStatus;
import pt.ua.cantinago.payments.domain.ChargeType;
import pt.ua.cantinago.rentals.domain.Rental;
import pt.ua.cantinago.rentals.domain.RentalStatus;

/**
 * A rental with what was charged (US9.4). Amounts are null when there was no such charge;
 * {@code overtimeStatus} says whether the overtime was accepted or is still to collect.
 */
public record RentalDto(Long id, String ebikeCode, Long startStationId, Instant startedAt, int maxRentalMinutes,
        Long endStationId, Instant endedAt, Long durationMinutes, RentalStatus status, BigDecimal deposit,
        BigDecimal depositRefunded, BigDecimal overtime, ChargeStatus overtimeStatus) {

    static RentalDto from(Rental r, List<Charge> charges) {
        Charge overtime = find(charges, ChargeType.OVERTIME);
        return new RentalDto(r.getId(), r.getEbikeCode(), r.getStartStationId(), r.getStartedAt(),
                r.getMaxRentalMinutes(), r.getEndStationId(), r.getEndedAt(),
                r.getEndedAt() == null ? null : Duration.between(r.getStartedAt(), r.getEndedAt()).toMinutes(),
                r.getStatus(), acceptedAmount(charges, ChargeType.DEPOSIT),
                acceptedAmount(charges, ChargeType.DEPOSIT_REFUND),
                overtime == null ? null : overtime.getAmount(), overtime == null ? null : overtime.getStatus());
    }

    private static Charge find(List<Charge> charges, ChargeType type) {
        return charges.stream().filter(c -> c.getType() == type).findFirst().orElse(null);
    }

    private static BigDecimal acceptedAmount(List<Charge> charges, ChargeType type) {
        Charge c = find(charges, type);
        return c == null || c.getStatus() != ChargeStatus.ACCEPTED ? null : c.getAmount();
    }
}
