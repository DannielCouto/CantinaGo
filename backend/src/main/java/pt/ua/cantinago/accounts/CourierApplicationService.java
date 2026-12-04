package pt.ua.cantinago.accounts;

import java.time.Clock;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.cantinago.accounts.domain.CourierApplication;
import pt.ua.cantinago.accounts.domain.CourierApplicationRepository;
import pt.ua.cantinago.accounts.domain.CourierApplicationStatus;
import pt.ua.cantinago.accounts.domain.Role;
import pt.ua.cantinago.accounts.domain.StudentNumber;
import pt.ua.cantinago.accounts.domain.UserAccount;
import pt.ua.cantinago.accounts.domain.UserAccountRepository;
import pt.ua.cantinago.backoffice.UsageRulesService;

/**
 * US1.2: a student applies to be a courier; US1.3: the service manager approves or rejects the
 * application. Only approval adds the COURIER role (BR11), so every courier endpoint keeps
 * pending candidates out without further checks.
 */
@Service
public class CourierApplicationService {

    private final CourierApplicationRepository applications;
    private final UserAccountRepository users;
    private final UsageRulesService rules;
    private final Clock clock;

    public CourierApplicationService(CourierApplicationRepository applications, UserAccountRepository users,
            UsageRulesService rules, Clock clock) {
        this.applications = applications;
        this.users = users;
        this.rules = rules;
        this.clock = clock;
    }

    @Transactional
    public CourierApplication apply(long userId, String studentNumber) {
        if (!StudentNumber.isValid(studentNumber)) {
            throw new InvalidStudentNumberException();
        }
        if (user(userId).hasRole(Role.COURIER)) {
            throw new CourierApplicationConflictException("User " + userId + " is already a courier");
        }
        if (applications.existsByUserIdAndStatus(userId, CourierApplicationStatus.PENDING)) {
            throw new CourierApplicationConflictException("User " + userId + " already has a pending application");
        }
        return applications.save(new CourierApplication(userId, studentNumber, clock.instant()));
    }

    /** The user's latest application, if any. */
    @Transactional(readOnly = true)
    public Optional<CourierApplication> mine(long userId) {
        return applications.findFirstByUserIdOrderByAppliedAtDesc(userId);
    }

    @Transactional(readOnly = true)
    public List<CourierApplication> pending() {
        return applications.findByStatusOrderByAppliedAt(CourierApplicationStatus.PENDING);
    }

    @Transactional
    public CourierApplication approve(long applicationId, long managerId, boolean safetyTrainingDone) {
        CourierApplication application = pendingApplication(applicationId);
        if (rules.current().safetyTrainingRequired() && !safetyTrainingDone) {
            throw new SafetyTrainingRequiredException();
        }
        application.approve(managerId, clock.instant());
        UserAccount user = user(application.getUserId());
        Set<Role> roles = EnumSet.copyOf(user.getRoles());
        roles.add(Role.COURIER);
        user.setRoles(roles);
        users.save(user);
        return applications.save(application);
    }

    @Transactional
    public CourierApplication reject(long applicationId, long managerId, String reason) {
        CourierApplication application = pendingApplication(applicationId);
        application.reject(managerId, reason, clock.instant());
        return applications.save(application);
    }

    private CourierApplication pendingApplication(long id) {
        CourierApplication application = applications.findLockedById(id)
                .orElseThrow(() -> new CourierApplicationNotFoundException(id));
        if (application.getStatus() != CourierApplicationStatus.PENDING) {
            throw new CourierApplicationConflictException(
                    "Courier application " + id + " was already " + application.getStatus().name().toLowerCase());
        }
        return application;
    }

    private UserAccount user(long id) {
        return users.findById(id).orElseThrow(() -> new UserNotFoundException(id));
    }
}
