package com.chtrembl.petstoreapp.security;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.assertj.core.api.Assertions.assertThat;

class ExternalIdLogoutSuccessHandlerTest {

    private static MockHttpServletRequest request(String scheme, String host, int port) {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/logout");
        request.setScheme(scheme);
        request.setServerName(host);
        request.setServerPort(port);
        return request;
    }

    @Test
    void redirectsToExternalIdLogoutWithEncodedHttpsBaseUrl() throws Exception {
        // Arrange
        ExternalIdLogoutSuccessHandler handler = new ExternalIdLogoutSuccessHandler("petshop");
        MockHttpServletResponse response = new MockHttpServletResponse();

        // Act
        handler.onLogoutSuccess(request("https", "app.azurewebsites.net", 443), response, null);

        // Assert
        assertThat(response.getRedirectedUrl()).isEqualTo(
                "https://petshop.ciamlogin.com/petshop.onmicrosoft.com/oauth2/v2.0/logout"
                        + "?post_logout_redirect_uri=https%3A%2F%2Fapp.azurewebsites.net%2F");
    }

    @Test
    void omitsDefaultHttpsPort() throws Exception {
        // Arrange
        ExternalIdLogoutSuccessHandler handler = new ExternalIdLogoutSuccessHandler("petshop");
        MockHttpServletResponse response = new MockHttpServletResponse();

        // Act
        handler.onLogoutSuccess(request("https", "app.azurewebsites.net", 443), response, null);

        // Assert
        assertThat(response.getRedirectedUrl()).doesNotContain("443");
    }

    @Test
    void keepsNonDefaultPortForLocalRun() throws Exception {
        // Arrange
        ExternalIdLogoutSuccessHandler handler = new ExternalIdLogoutSuccessHandler("petshop");
        MockHttpServletResponse response = new MockHttpServletResponse();

        // Act
        handler.onLogoutSuccess(request("http", "localhost", 8080), response, null);

        // Assert
        assertThat(response.getRedirectedUrl())
                .endsWith("?post_logout_redirect_uri=http%3A%2F%2Flocalhost%3A8080%2F");
    }

    @Test
    void fallsBackToRootWhenTenantIsEmpty() throws Exception {
        // Arrange
        ExternalIdLogoutSuccessHandler handler = new ExternalIdLogoutSuccessHandler("");
        MockHttpServletResponse response = new MockHttpServletResponse();

        // Act
        handler.onLogoutSuccess(request("https", "app.azurewebsites.net", 443), response, null);

        // Assert
        assertThat(response.getRedirectedUrl()).isEqualTo("/");
    }
}
