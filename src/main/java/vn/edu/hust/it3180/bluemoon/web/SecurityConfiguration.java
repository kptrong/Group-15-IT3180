package vn.edu.hust.it3180.bluemoon.web;

import java.sql.SQLException;
import java.util.List;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.authentication.AuthenticationServiceException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.session.SessionRegistry;
import org.springframework.security.core.session.SessionRegistryImpl;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.session.HttpSessionEventPublisher;
import vn.edu.hust.it3180.bluemoon.account.AccountIdentity;
import vn.edu.hust.it3180.bluemoon.account.AccountService;

@Configuration(proxyBeanMethods = false)
public class SecurityConfiguration {
    @Bean
    AuthenticationProvider blueMoonAuthenticationProvider(AccountService accounts) {
        return new DatabaseAuthenticationProvider(accounts);
    }

    @Bean
    SessionRegistry sessions() {
        return new SessionRegistryImpl();
    }

    @Bean
    HttpSessionEventPublisher sessionEvents() {
        return new HttpSessionEventPublisher();
    }

    @Bean
    SecurityFilterChain webSecurity(HttpSecurity http, SessionRegistry sessions) throws Exception {
        return http.authorizeHttpRequests(rules -> rules
                        .requestMatchers("/css/**", "/js/workspace.js", "/dang-nhap", "/dang-ky", "/kich-hoat", "/error").permitAll()
                        .requestMatchers("/tai-khoan", "/tai-khoan/**", "/cau-hinh").hasRole("CAP_TAI_KHOAN")
                        .requestMatchers("/ky-thuat", "/ky-thuat/**").hasRole("KY_THUAT_VIEN")
                        .requestMatchers("/ca-nhan", "/ca-nhan/**").hasAnyRole("CAP_TAI_KHOAN", "NGHIEP_VU", "KY_THUAT_VIEN")
                        // Chỉ chia sẻ các báo cáo và đường dẫn đọc chi tiết của báo cáo.
                        .requestMatchers(HttpMethod.GET, "/", "/thong-ke", "/dong-gop", "/thu-phi", "/thu-phi/doi-soat",
                                "/thu-phi/dong-gop/thong-ke", "/thu-phi/{id:\\d+}", "/thu-phi/{id:\\d+}/bien-lai/{reference}",
                                "/khoan-thu/lich-su-sinh-phieu", "/khoan-thu/lich-su-sinh-phieu/{id:\\d+}")
                        .hasAnyRole("CAP_TAI_KHOAN", "NGHIEP_VU")
                        .requestMatchers(HttpMethod.POST, "/thu-phi/*/thu", "/thu-phi/dong-gop").denyAll()
                        .requestMatchers("/dong-gop/**", "/thong-bao", "/thong-bao/**",
                                "/cu-tru", "/cu-tru/**", "/api/cu-tru/**", "/js/resident-picker.js",
                                "/thiet-bi", "/thiet-bi/**", "/khoan-thu", "/khoan-thu/**", "/thu-phi", "/thu-phi/**")
                        .hasRole("NGHIEP_VU")
                        .requestMatchers(HttpMethod.GET, "/cu-dan", "/cu-dan/**", "/js/resident-payment.js").hasRole("RESIDENT")
                        .requestMatchers(HttpMethod.POST, "/cu-dan/gui-xe", "/cu-dan/ho-so/thong-tin",
                                "/cu-dan/ho-so/doi-mat-khau", "/cu-dan/phan-anh", "/cu-dan/thong-bao/*/doc",
                                "/cu-dan/phieu-phi/*/nop-tien/*/huy", "/cu-dan/dong-gop/*/gui", "/cu-dan/dong-gop/*/huy",
                                "/cu-dan/phieu-phi/*/nop-tien", "/cu-dan/phieu-phi/*/qr-demo").hasRole("RESIDENT")
                        .anyRequest().denyAll())
                .formLogin(form -> form.loginPage("/dang-nhap").loginProcessingUrl("/dang-nhap")
                        .successHandler((request, response, authentication) -> {
                            var account = (AccountIdentity) authentication.getPrincipal();
                            response.sendRedirect(request.getContextPath() + homeFor(account));
                        }).failureUrl("/dang-nhap?loi"))
                .logout(logout -> logout.logoutUrl("/dang-xuat").logoutSuccessUrl("/dang-nhap?daThoat")
                        .invalidateHttpSession(true).clearAuthentication(true).deleteCookies("JSESSIONID"))
                .sessionManagement(session -> session.maximumSessions(-1).sessionRegistry(sessions)
                        .expiredUrl("/dang-nhap?daThoat"))
                .csrf(Customizer.withDefaults())
                .build();
    }

    static String homeFor(AccountIdentity account) {
        return switch (account.role()) {
            case RESIDENT -> ResidentPortalController.HOME;
            case KY_THUAT_VIEN -> "/ky-thuat/cong-viec";
            default -> "/";
        };
    }

    private record DatabaseAuthenticationProvider(AccountService accounts) implements AuthenticationProvider {
        @Override
        public Authentication authenticate(Authentication authentication) {
            String password = authentication.getCredentials() instanceof String value ? value : null;
            try {
                var account = accounts.authenticate(authentication.getName(), password)
                        .orElseThrow(() -> new BadCredentialsException("Không thể đăng nhập với thông tin đã nhập."));
                return UsernamePasswordAuthenticationToken.authenticated(account, null,
                        List.of(new SimpleGrantedAuthority("ROLE_" + account.role().name())));
            } catch (SQLException failure) {
                throw new AuthenticationServiceException("Không thể kết nối dữ liệu tài khoản.", failure);
            }
        }

        @Override
        public boolean supports(Class<?> type) {
            return UsernamePasswordAuthenticationToken.class.isAssignableFrom(type);
        }
    }
}
