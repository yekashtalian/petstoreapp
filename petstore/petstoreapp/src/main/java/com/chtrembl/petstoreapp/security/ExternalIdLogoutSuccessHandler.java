package com.chtrembl.petstoreapp.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.authentication.logout.LogoutSuccessHandler;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

@Slf4j
class ExternalIdLogoutSuccessHandler implements LogoutSuccessHandler {

    private final String tenantDomain;

    ExternalIdLogoutSuccessHandler(String tenantDomain) {
        this.tenantDomain = tenantDomain;
    }

    @Override
    public void onLogoutSuccess(HttpServletRequest request, HttpServletResponse response,
                                Authentication authentication) throws IOException {
        if (tenantDomain == null || tenantDomain.isEmpty()) {
            log.warn("AZURE_TENANT_DOMAIN not configured, using default logout");
            response.sendRedirect("/");
            return;
        }

        String baseUrl = ServletUriComponentsBuilder.fromContextPath(request).path("/").toUriString();
        response.sendRedirect("https://" + tenantDomain + ".ciamlogin.com/" + tenantDomain
                + ".onmicrosoft.com/oauth2/v2.0/logout?post_logout_redirect_uri="
                + URLEncoder.encode(baseUrl, StandardCharsets.UTF_8));
    }
}
