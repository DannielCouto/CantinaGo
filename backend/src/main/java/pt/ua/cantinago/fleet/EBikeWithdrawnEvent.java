package pt.ua.cantinago.fleet;

/** An e-bike went to maintenance: whoever holds a reservation on it loses it. */
public record EBikeWithdrawnEvent(long ebikeId, String code) {}
