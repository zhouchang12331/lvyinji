package com.lvyinji.account.controller;

import com.lvyinji.account.dto.AccountProfile;
import com.lvyinji.account.dto.LoginRequest;
import com.lvyinji.account.dto.RegisterRequest;
import com.lvyinji.account.service.AccountService;
import com.lvyinji.customer.CustomerService;
import com.lvyinji.store.StoreData;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.session.SessionAuthenticationStrategy;
import org.springframework.security.web.authentication.logout.SecurityContextLogoutHandler;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
    private final AccountService accountService;
    private final AuthenticationManager authenticationManager;
    private final SecurityContextRepository contextRepository;
    private final SessionAuthenticationStrategy sessionStrategy;
    private final CustomerService customers;
    private final StoreData data;

    public AuthController(AccountService accountService, AuthenticationManager authenticationManager,
                          SecurityContextRepository contextRepository, SessionAuthenticationStrategy sessionStrategy,
                          CustomerService customers, StoreData data) {
        this.accountService = accountService;
        this.authenticationManager = authenticationManager;
        this.contextRepository = contextRepository;
        this.sessionStrategy = sessionStrategy;
        this.customers = customers;
        this.data = data;
    }

    @GetMapping("/csrf")
    public CsrfToken csrf(CsrfToken token) {
        return token;
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public void register(@RequestBody RegisterRequest registration) {
        accountService.register(registration);
    }

    @PostMapping("/login")
    public AccountProfile login(@RequestBody LoginRequest credentials,
                                HttpServletRequest request, HttpServletResponse response) {
        String username = accountService.requireUsername(credentials.username());
        String password = accountService.requirePassword(credentials.password());
        Authentication authentication;
        try {
            authentication = authenticationManager.authenticate(
                    UsernamePasswordAuthenticationToken.unauthenticated(username, password));
        } catch (BadCredentialsException | DisabledException ex) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "用户名或密码错误，或账号已停用");
        }

        AccountProfile profile = accountService.getProfile(authentication.getName());
        sessionStrategy.onAuthentication(authentication, request, response);
        var context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(authentication);
        SecurityContextHolder.setContext(context);
        contextRepository.saveContext(context, request, response);
        return profile;
    }

    @PutMapping("/password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void changePassword(Authentication authentication, @RequestBody CustomerService.Password form,
                               HttpServletRequest request, HttpServletResponse response) {
        data.requirePermission(authentication.getName(), "PROFILE_SELF");
        customers.changePassword(data.userId(authentication.getName()), form);
        new SecurityContextLogoutHandler().logout(request, response, authentication);
    }

    @GetMapping("/me")
    public AccountProfile me(Authentication authentication) {
        return accountService.getProfile(authentication.getName());
    }
}
