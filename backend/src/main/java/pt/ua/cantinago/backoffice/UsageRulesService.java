package pt.ua.cantinago.backoffice;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.cantinago.backoffice.domain.UsageRulesEntity;
import pt.ua.cantinago.backoffice.domain.UsageRulesRepository;

/** US7.14: the service manager edits the usage rules; every module reads the current ones here. */
@Service
public class UsageRulesService {

    private final UsageRulesRepository repository;

    public UsageRulesService(UsageRulesRepository repository) {
        this.repository = repository;
    }

    @Transactional(readOnly = true)
    public UsageRules current() {
        return row().toRules();
    }

    @Transactional
    public UsageRules update(UsageRules rules) {
        UsageRulesEntity row = row();
        row.apply(rules);
        return repository.save(row).toRules();
    }

    private UsageRulesEntity row() {
        return repository.findById(UsageRulesEntity.ID)
                .orElseThrow(() -> new IllegalStateException("usage_rules row is missing (migration V4)"));
    }
}
