package pt.ua.cantinago.accounts.api;

import java.util.List;
import pt.ua.cantinago.accounts.domain.UserAccount;

public record UserDto(Long id, String name, String email, List<String> roles) {

    static UserDto from(UserAccount u) {
        return new UserDto(u.getId(), u.getName(), u.getEmail(),
                u.getRoles().stream().map(Enum::name).sorted().toList());
    }
}
