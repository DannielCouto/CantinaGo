package pt.ua.cantinago.maintenance.domain;

import java.util.Locale;
import java.util.regex.Pattern;

/** BR9: critical faults (battery, brakes) have a shorter SLA. */
public enum Severity {
    NORMAL,
    CRITICAL;

    private static final Pattern CRITICAL_FAULT = Pattern.compile("batter|bateria|brake|trav");

    /** Severity of a fault described by the telemetry or a courier. */
    public static Severity ofFault(String fault) {
        return fault != null && CRITICAL_FAULT.matcher(fault.toLowerCase(Locale.ROOT)).find() ? CRITICAL : NORMAL;
    }
}
