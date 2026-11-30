package com.auctionlive.config;
import org.springframework.context.annotation.*;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.csrf.HttpSessionCsrfTokenRepository;
@Configuration
public class SecurityConfig {
 @Bean PasswordEncoder passwordEncoder(){return new BCryptPasswordEncoder(12);}
 @Bean HttpSessionSecurityContextRepository contextRepository(){return new HttpSessionSecurityContextRepository();}
 @Bean SecurityFilterChain security(HttpSecurity http,HttpSessionSecurityContextRepository contexts) throws Exception {
 return http.securityContext(c->c.securityContextRepository(contexts))
 .csrf(c->c.csrfTokenRepository(new HttpSessionCsrfTokenRepository()))
 .authorizeHttpRequests(a->a.dispatcherTypeMatchers(jakarta.servlet.DispatcherType.ERROR).permitAll().requestMatchers("/actuator/health","/api/v1/auth/csrf","/api/v1/auth/register","/api/v1/auth/login","/api/v1/auth/verification/**","/api/v1/auth/recovery/**").permitAll().requestMatchers("/api/v1/admin/**").hasRole("ADMIN").requestMatchers("/api/v1/me/avatar","/api/v1/me/sessions","/api/v1/me/sessions/revoke","/api/v1/me/profile","/api/v1/me/password","/api/v1/wallet/ledger","/api/v1/me","/api/v1/wallet","/api/v1/auth/logout","/api/v1/rooms","/api/v1/rooms/**","/ws","/ws/stomp").authenticated().anyRequest().denyAll())
 .exceptionHandling(e->e.authenticationEntryPoint((req,res,ex)->res.sendError(401)))
 .logout(l->l.logoutUrl("/api/v1/auth/logout").logoutSuccessHandler((req,res,auth)->res.setStatus(204))).build();
 }
}
