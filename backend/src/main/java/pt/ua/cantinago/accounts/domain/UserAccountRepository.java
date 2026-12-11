package pt.ua.cantinago.accounts.domain;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UserAccountRepository extends JpaRepository<UserAccount, Long> {

    Optional<UserAccount> findByEmailIgnoreCase(String email);

    boolean existsByEmailIgnoreCase(String email);

    List<UserAccount> findAllByOrderByName();

    List<UserAccount> findAllByCreatedByOrderByName(Long createdBy);

    List<UserAccount> findByPasswordHashIsNull();
}
