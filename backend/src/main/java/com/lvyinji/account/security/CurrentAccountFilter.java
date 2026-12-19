package com.lvyinji.account.security;

import java.io.IOException;

import com.lvyinji.account.service.AccountService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.logout.SecurityContextLogoutHandler;
import org.springframework.web.filter.OncePerRequestFilter;

final class CurrentAccountFilter extends OncePerRequestFilter {
    private final AccountService accountService;
    private final SecurityContextLogoutHandler logoutHandler = new SecurityContextLogoutHandler();

    CurrentAccountFilter(AccountService accountService) {
        this.accountService = accountService;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        // 请求进来时检查会话仍然有效，使停用账号或变更认证版本后旧会话失效。
        if (authentication != null && !accountService.isSessionValid(authentication)) {
            logoutHandler.logout(request, response, authentication);
        }
        chain.doFilter(request, response);
    }
}

