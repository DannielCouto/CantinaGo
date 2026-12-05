package pt.ua.cantinago.backoffice;

import java.util.List;

/** US11.3: tickets closed in a period, how many within the SLA (BR9), repair times and the late ones. */
public record RepairStats(long ticketsClosed, long ticketsWithinSla, Double averageRepairMinutes,
        Long maxRepairMinutes, List<LateTicket> lateTickets) {}
