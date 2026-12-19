package com.lvyinji.account.service;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.regex.Pattern;

import com.lvyinji.account.dto.AccountProfile;
import com.lvyinji.account.dto.RegisterRequest;
import com.lvyinji.account.mapper.AccountMapper;
import com.lvyinji.account.model.Account;
import com.lvyinji.cache.SpringQueryCache;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import com.lvyinji.account.model.SessionUser;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.core.type.TypeReference;

@Service
public class AccountService implements UserDetailsService {
    private static final Pattern USERNAME = Pattern.compile("[\\p{L}\\p{N}_]{3,48}");
    private static final int BCRYPT_MAX_BYTES = 72;

    private final AccountMapper accountMapper;
    private final PasswordEncoder passwordEncoder;
    private final SpringQueryCache cache;

    public AccountService(AccountMapper accountMapper, PasswordEncoder passwordEncoder, SpringQueryCache cache) {
        this.accountMapper = accountMapper;
        this.passwordEncoder = passwordEncoder;
        this.cache = cache;
    }

    public void register(RegisterRequest registration) {
        String username = requireUsername(registration.username());
        String password = requirePassword(registration.password());
        if (password.codePointCount(0, password.length()) < 8) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "密码至少需要 8 个字符");
        }
        if (!password.equals(registration.confirmPassword())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "两次输入的密码不一致");
        }
        String hash = passwordEncoder.encode(password);
        try {
            if (accountMapper.insertCustomer(username, hash) != 1) {
                throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "顾客角色尚未初始化");
            }
        } catch (DataIntegrityViolationException ex) {
            if (accountMapper.findByUsername(username) != null) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "用户名已存在");
            }
            throw ex;
        }
    }

    public String requireUsername(String input) {
        String username = input == null ? "" : input.strip();
        if (!USERNAME.matcher(username).matches()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "用户名须为 3 至 48 位字母、数字或下划线");
        }
        return username;
    }

    public String requirePassword(String password) {
        if (password == null || password.isBlank()
                || password.getBytes(StandardCharsets.UTF_8).length > BCRYPT_MAX_BYTES) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "请输入密码，且长度不得超过 72 字节");
        }
        return password;
    }

    @Override
    public UserDetails loadUserByUsername(String username) {
        Account account = requireAccount(username);
        return new SessionUser(account);
    }

    public AccountProfile getProfile(String username) {
        Account account = requireAccount(username);
        String role = account.roleCode();
        // 登录成功和 /me 共用角色权限列表，仅用于页面展示。接口授权仍查询数据库。
        List<String> permissions = cache.get(rolePermissionsKey(role), new TypeReference<>() {},
                () -> accountMapper.findRolePermissions(role));
        return new AccountProfile(account.username(), role, permissions);
    }

    public void evictRolePermissionsAfterCommit(String roleCode) {
        cache.evictAfterCommit(rolePermissionsKey(roleCode));
    }

    private String rolePermissionsKey(String roleCode) {
        return "profile:permissions:" + roleCode;
    }

    public boolean isSessionValid(Authentication authentication) {
        Account account = accountMapper.findByUsername(authentication.getName());
        return account != null && account.enabled() == 1 && authentication.getPrincipal() instanceof SessionUser user
                && user.authVersion() == account.authVersion() && authentication.getAuthorities().stream()
                .anyMatch(authority -> authority.getAuthority().equals("ROLE_" + account.roleCode()));
    }

    private Account requireAccount(String username) {
        Account account = accountMapper.findByUsername(username);
        if (account == null) {
            throw new UsernameNotFoundException("账号不存在");
        }
        return account;
    }
}
