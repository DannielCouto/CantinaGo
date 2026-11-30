package pt.ua.cantinago.fleet;

import pt.ua.cantinago.fleet.domain.EBikeType;

/**
 * What other modules see of an e-bike. {@code stationId} is where the bike was before the
 * operation (null while in use).
 */
public record BikeRef(long id, String code, EBikeType type, Long stationId) {}
