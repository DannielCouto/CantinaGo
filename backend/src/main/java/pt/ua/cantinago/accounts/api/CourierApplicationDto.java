package pt.ua.cantinago.accounts.api;

import java.time.Instant;
import pt.ua.cantinago.accounts.domain.CourierApplication;
import pt.ua.cantinago.accounts.domain.CourierApplicationStatus;
import pt.ua.cantinago.accounts.domain.UserAccount;

/** A courier application with the candidate's name and email, for the manager's list (US1.3). */
public record CourierApplicationDto(long id, long userId, String name, String email, String studentNumber,
        CourierApplicationStatus status, Instant appliedAt, Instant decidedAt, String rejectionReason) {

    static CourierApplicationDto from(CourierApplication a, UserAccount user) {
        return new CourierApplicationDto(a.getId(), a.getUserId(), user == null ? "" : user.getName(),
                user == null ? "" : user.getEmail(), a.getStudentNumber(), a.getStatus(), a.getAppliedAt(),
                a.getDecidedAt(), a.getRejectionReason());
    }
}
