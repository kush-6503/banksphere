package com.banksphere.controller;
import com.banksphere.dto.ApiDtos.*;
import com.banksphere.entity.AppUser;
import com.banksphere.exception.ApiException;
import com.banksphere.repository.UserRepository;
import jakarta.servlet.http.*;
import jakarta.validation.Valid;
import org.springframework.http.*;
import org.springframework.security.authentication.*;
import org.springframework.security.core.*;
import org.springframework.security.core.context.*;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.security.web.authentication.logout.SecurityContextLogoutHandler;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import java.util.Map;
@RestController @RequestMapping("/api/auth")
public class AuthController {
 private final UserRepository users;private final PasswordEncoder passwords;private final AuthenticationManager auth;
 private final HttpSessionSecurityContextRepository contextRepo=new HttpSessionSecurityContextRepository();
 public AuthController(UserRepository u,PasswordEncoder p,AuthenticationManager a){users=u;passwords=p;auth=a;}
 @GetMapping("/csrf") public Map<String,String> csrf(CsrfToken token){return Map.of("token",token.getToken());}
 @PostMapping("/register") @Transactional public ResponseEntity<UserView> register(@Valid @RequestBody Register req){
  if(users.findByEmailIgnoreCase(req.email().trim()).isPresent())throw new ApiException(HttpStatus.CONFLICT,"Email already registered");
  AppUser u=new AppUser();u.fullName=req.fullName().trim();u.email=req.email().trim().toLowerCase();
  u.passwordHash=passwords.encode(req.password());u.role="CUSTOMER";
  return ResponseEntity.status(HttpStatus.CREATED).body(UserView.of(users.save(u)));
 }
 @PostMapping("/login") public UserView login(@Valid @RequestBody Login req,HttpServletRequest request,HttpServletResponse response){
  Authentication checked=auth.authenticate(new UsernamePasswordAuthenticationToken(req.email(),req.password()));
  request.getSession(true);request.changeSessionId();SecurityContext context=SecurityContextHolder.createEmptyContext();context.setAuthentication(checked);
  SecurityContextHolder.setContext(context);contextRepo.saveContext(context,request,response);
  return UserView.of(users.findByEmailIgnoreCase(checked.getName()).orElseThrow());
 }
 @GetMapping("/me") public UserView me(Authentication a){return UserView.of(users.findByEmailIgnoreCase(a.getName()).orElseThrow());}
 @PostMapping("/logout") public Map<String,Boolean> logout(HttpServletRequest req,HttpServletResponse res,Authentication a){
  new SecurityContextLogoutHandler().logout(req,res,a);return Map.of("ok",true);
 }
}
