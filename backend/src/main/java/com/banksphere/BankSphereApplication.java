package com.banksphere;
import com.banksphere.entity.AppUser;
import com.banksphere.repository.UserRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.security.crypto.password.PasswordEncoder;
@SpringBootApplication
public class BankSphereApplication {
 public static void main(String[] args) { SpringApplication.run(BankSphereApplication.class,args); }
 @Bean CommandLineRunner demoAdmin(UserRepository users, PasswordEncoder passwords,
  @Value("${app.admin.email:}") String email, @Value("${app.admin.password:}") String password) {
  return args -> {if(!email.isBlank() && !password.isBlank() && users.findByEmailIgnoreCase(email).isEmpty()) {
    AppUser admin=new AppUser();admin.fullName="Simulation Administrator";admin.email=email.toLowerCase();
    admin.passwordHash=passwords.encode(password);admin.role="ADMIN";users.save(admin);
  }};
 }
}
