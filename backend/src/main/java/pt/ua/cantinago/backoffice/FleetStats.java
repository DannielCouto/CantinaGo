package pt.ua.cantinago.backoffice;

/** US11.3: e-bikes in the fleet (not retired) and how many are out of maintenance right now. */
public record FleetStats(long ebikes, long availableNow) {}
