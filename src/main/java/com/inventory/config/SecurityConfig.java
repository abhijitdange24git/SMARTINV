package com.inventory.config;

import com.inventory.security.RoleBasedAuthenticationSuccessHandler;
import com.inventory.security.CustomAuthenticationFailureHandler;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

        private final RoleBasedAuthenticationSuccessHandler authenticationSuccessHandler;
        private final CustomAuthenticationFailureHandler authenticationFailureHandler;

        public SecurityConfig(RoleBasedAuthenticationSuccessHandler authenticationSuccessHandler,
                        CustomAuthenticationFailureHandler authenticationFailureHandler) {
                this.authenticationSuccessHandler = authenticationSuccessHandler;
                this.authenticationFailureHandler = authenticationFailureHandler;
        }

        @Bean
        public static PasswordEncoder passwordEncoder() {
                return new BCryptPasswordEncoder();
        }

        @Bean
        public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
                http.csrf(csrf -> csrf.disable())
                                .authorizeHttpRequests((authorize) -> authorize
                                                .requestMatchers("/").permitAll()
                                                .requestMatchers("/debug/ping").permitAll()
                                                .requestMatchers("/error").permitAll()
                                                .requestMatchers("/access-denied").permitAll()
                                                .requestMatchers("/register").permitAll()
                                                .requestMatchers("/login").permitAll()
                                                .requestMatchers("/css/**").permitAll()
                                                .requestMatchers("/js/**").permitAll()
                                                .requestMatchers("/images/**").permitAll()
                                                .requestMatchers("/img/**").permitAll()
                                                .requestMatchers("/api/supplier/**", "/supplier/**")
                                                .hasRole("SUPPLIER")
                                                .requestMatchers("/purchases", "/purchases/**", "/admin/orders",
                                                                "/admin/orders/**")
                                                .hasAnyRole("ADMIN", "MANAGER")
                                                .requestMatchers("/api/admin/**", "/admin/**", "/admin-workspace/**",
                                                                "/user-managment/**", "/users/**")
                                                .hasRole("ADMIN")
                                                .requestMatchers("/api/products/**", "/products/**", "/inventory/**")
                                                .hasAnyRole("ADMIN", "MANAGER")
                                                .requestMatchers("/api/suppliers/**", "/suppliers/**")
                                                .hasAnyRole("ADMIN", "MANAGER")
                                                .requestMatchers("/api/purchase-orders/**")
                                                .hasAnyRole("ADMIN", "MANAGER")
                                                .requestMatchers("/api/reports/**", "/reports/**")
                                                .hasAnyRole("ADMIN", "MANAGER")
                                                .requestMatchers(HttpMethod.POST, "/sales/record")
                                                .hasAnyRole("ADMIN", "STAFF", "MANAGER")
                                                .requestMatchers("/api/sales/**", "/sales/**")
                                                .hasAnyRole("ADMIN", "MANAGER", "STAFF")
                                                .requestMatchers("/api/payments/**")
                                                .hasAnyRole("ADMIN", "MANAGER")
                                                .requestMatchers("/dashboard", "/metrics/**", "/api/prediction/**")
                                                .hasAnyRole("ADMIN", "MANAGER")
                                                .anyRequest().authenticated())
                                .formLogin(
                                                form -> form
                                                                .loginPage("/login")
                                                                .loginProcessingUrl("/login")
                                                                .successHandler(authenticationSuccessHandler)
                                                                .failureHandler(authenticationFailureHandler)
                                                                .permitAll())
                                .logout(
                                                logout -> logout
                                                                .logoutUrl("/logout")
                                                                .logoutSuccessUrl("/login?logout")
                                                                .permitAll())
                                .exceptionHandling(exception -> exception.accessDeniedPage("/access-denied"));
                return http.build();
        }
}
