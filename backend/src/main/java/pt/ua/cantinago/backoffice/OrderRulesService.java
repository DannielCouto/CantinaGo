package pt.ua.cantinago.backoffice;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.cantinago.backoffice.domain.OrderRulesEntity;
import pt.ua.cantinago.backoffice.domain.OrderRulesRepository;

/** Delivery rules (BR8, BR10, BR13, BR15, BR17): the manager edits them; orders read them here. */
@Service
public class OrderRulesService {

    private final OrderRulesRepository repository;

    public OrderRulesService(OrderRulesRepository repository) {
        this.repository = repository;
    }

    @Transactional(readOnly = true)
    public OrderRules current() {
        return row().toRules();
    }

    @Transactional
    public OrderRules update(OrderRules rules) {
        OrderRulesEntity row = row();
        row.apply(rules);
        return row.toRules();
    }

    private OrderRulesEntity row() {
        return repository.findById(OrderRulesEntity.ID)
                .orElseThrow(() -> new IllegalStateException("order_rules row is missing (migration V9)"));
    }
}
