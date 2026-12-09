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
import org.springframework.security.web.SecurityFilterChain;
import vn.edu.hust.it3180.bluemoon.account.AccountService;

@Configuration(proxyBeanMethods = false)
public class SecurityConfiguration {
    @Bean
    AuthenticationProvider blueMoonAuthenticationProvider(AccountService accounts) {
        return new DatabaseAuthenticationProvider(accounts);
    }

    @Bean
    SecurityFilterChain webSecurity(HttpSecurity http) throws Exception {
        return http.authorizeHttpRequests(rules -> rules
                        .requestMatchers("/css/**", "/dang-nhap", "/dang-ky", "/kich-hoat", "/error").permitAll()
                        .requestMatchers("/tai-khoan", "/tai-khoan/**").hasRole("CAP_TAI_KHOAN")
                        .requestMatchers("/khoan-thu/thiet-lap", "/khoan-thu/thiet-lap/**").hasRole("CAP_TAI_KHOAN")
                        // TV06: sửa, hủy và ghi sai lệch phiếu chỉ dành cho người có quyền cấp tài khoản.
                        .requestMatchers(HttpMethod.POST, "/thu-phi/*/sua", "/thu-phi/*/huy", "/thu-phi/*/sai-lech")
                        .hasRole("CAP_TAI_KHOAN")
                        .anyRequest().authenticated())
                .formLogin(form -> form.loginPage("/dang-nhap").loginProcessingUrl("/dang-nhap")
                        .defaultSuccessUrl("/", true).failureUrl("/dang-nhap?loi"))
                .logout(logout -> logout.logoutUrl("/dang-xuat").logoutSuccessUrl("/dang-nhap?daThoat")
                        .invalidateHttpSession(true).clearAuthentication(true).deleteCookies("JSESSIONID"))
                .csrf(Customizer.withDefaults())
                .build();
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
