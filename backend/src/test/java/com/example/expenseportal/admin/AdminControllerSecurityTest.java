package com.example.expenseportal.admin;

import java.util.List;

import com.example.expenseportal.audit.AuditService;
import com.example.expenseportal.config.AppSecurityProperties;
import com.example.expenseportal.config.SecurityConfig;
import com.example.expenseportal.security.RestSecurityHandlers;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Page;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(AdminController.class)
@Import({SecurityConfig.class, RestSecurityHandlers.class})
@EnableConfigurationProperties(AppSecurityProperties.class)
@TestPropertySource(properties = {
        "app.security.allowed-origins=http://localhost:4200",
        "app.security.rate-limit.requests-per-minute=1000"})
class AdminControllerSecurityTest {

    @Autowired MockMvc mvc;
    @MockitoBean AdminService adminService;
    @MockitoBean AuditService auditService;
    @MockitoBean JwtDecoder jwtDecoder;

    @Test
    void classLevelPreAuthorizeBlocksNonAdmins() throws Exception {
        mvc.perform(get("/api/admin/users")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_MANAGER"))))
                .andExpect(status().isForbidden());
    }

    @Test
    void adminCanReadAuditLog() throws Exception {
        given(auditService.latest(any())).willReturn(Page.empty());
        given(adminService.listUsers()).willReturn(List.of());
        mvc.perform(get("/api/admin/audit").with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))))
                .andExpect(status().isOk());
        mvc.perform(get("/api/admin/users").with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))))
                .andExpect(status().isOk());
    }
}
