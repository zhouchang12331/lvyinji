package com.lvyinji.admin;

import com.lvyinji.account.service.AccountService;
import com.lvyinji.store.StoreData;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.env.Environment;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

@Component
public class InitialAdministrator implements ApplicationRunner {
    private final Environment env;
    private final AccountService accounts;
    private final StoreData data;
    private final AdminService admin;
    private final PasswordEncoder encoder;

    public InitialAdministrator(Environment env, AccountService accounts, StoreData data,
                                AdminService admin, PasswordEncoder encoder) {
        this.env = env;
        this.accounts = accounts;
        this.data = data;
        this.admin = admin;
        this.encoder = encoder;
    }

    @Override
    public void run(ApplicationArguments args) {
        String password = env.getProperty("LVYIN_ADMIN_PASSWORD");
        if (password == null || password.isBlank()) {
            return;
        }
        String username = accounts.requireUsername(env.getProperty("LVYIN_ADMIN_USERNAME", "admin"));
        if (data.count("""
                SELECT COUNT(*) FROM SYS_USER U JOIN SYS_ROLE R ON R.ID=U.ROLE_ID
                WHERE R.ROLE_CODE='SUPER_ADMIN'
                """) == 0) {
            admin.createAccount(new AdminService.AccountInput(username, password, "SUPER_ADMIN"));
        }
    }
}

