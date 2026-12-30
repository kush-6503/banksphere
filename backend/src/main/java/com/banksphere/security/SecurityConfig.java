package com.banksphere.security;
import com.banksphere.repository.UserRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.*;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.*;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.userdetails.*;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfTokenRequestAttributeHandler;
import org.springframework.web.cors.*;
import java.util.List;
@Configuration
public class SecurityConfig {
 @Bean PasswordEncoder passwordEncoder(){return new BCryptPasswordEncoder(12);}
 @Bean UserDetailsService userDetails(UserRepository users){return email->users.findByEmailIgnoreCase(email)
  .map(u->User.withUsername(u.email).password(u.passwordHash).roles(u.role).build())
  .orElseThrow(()->new UsernameNotFoundException("Account not found"));}
 @Bean AuthenticationManager authManager(AuthenticationConfiguration config) throws Exception {return config.getAuthenticationManager();}
 @Bean CorsConfigurationSource cors(@Value("${app.allowed-origin}") String origin){
  CorsConfiguration c=new CorsConfiguration();c.setAllowedOrigins(List.of(origin));
  c.setAllowedMethods(List.of("GET","POST","PUT","PATCH","DELETE","OPTIONS"));
  c.setAllowedHeaders(List.of("Content-Type","X-XSRF-TOKEN"));c.setAllowCredentials(true);
  UrlBasedCorsConfigurationSource src=new UrlBasedCorsConfigurationSource();src.registerCorsConfiguration("/**",c);return src;
 }
 @Bean SecurityFilterChain chain(HttpSecurity http) throws Exception {
  var cookie=CookieCsrfTokenRepository.withHttpOnlyFalse();cookie.setCookieCustomizer(c->c.path("/").sameSite("Lax"));
  var handler=new CsrfTokenRequestAttributeHandler();handler.setCsrfRequestAttributeName(null);
  return http.cors(c->{}).csrf(c->c.csrfTokenRepository(cookie).csrfTokenRequestHandler(handler))
   .authorizeHttpRequests(a->a
    .requestMatchers(HttpMethod.GET,"/api/auth/csrf","/actuator/health","/swagger-ui/**","/v3/api-docs/**").permitAll()
    .requestMatchers(HttpMethod.POST,"/api/auth/register","/api/auth/login").permitAll()
    .requestMatchers("/api/admin/**").hasRole("ADMIN")
    .anyRequest().authenticated())
   .httpBasic(b->b.disable()).formLogin(f->f.disable()).logout(l->l.disable()).build();
 }
}
