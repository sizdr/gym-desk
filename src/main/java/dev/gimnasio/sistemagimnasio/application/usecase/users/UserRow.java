package dev.gimnasio.sistemagimnasio.application.usecase.users;

import dev.gimnasio.sistemagimnasio.domain.user.Role;
import dev.gimnasio.sistemagimnasio.domain.user.User;

public record UserRow(long id, String name, String username, Role role, boolean active) {
    public static UserRow of(User user) {
        return new UserRow(user.id(), user.name(), user.username(), user.role(), user.active());
    }
}
