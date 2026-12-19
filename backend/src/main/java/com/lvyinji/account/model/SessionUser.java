package com.lvyinji.account.model;

import java.io.Serial;
import java.util.List;

import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.User;

public final class SessionUser extends User {
    @Serial
    private static final long serialVersionUID = 1L;

    private final long authVersion;

    public SessionUser(Account account) {
        super(account.username(), account.passwordHash(), account.enabled() == 1, true, true, true,
                List.of(new SimpleGrantedAuthority("ROLE_" + account.roleCode())));
        this.authVersion = account.authVersion();
    }

    public long authVersion() {
        return authVersion;
    }
}

