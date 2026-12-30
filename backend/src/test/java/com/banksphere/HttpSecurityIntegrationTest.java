package com.banksphere;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.banksphere.entity.AppUser;
import com.banksphere.entity.BankAccount;
import com.banksphere.repository.AccountRepository;
import com.banksphere.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import java.util.UUID;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest @AutoConfigureMockMvc @Testcontainers
class HttpSecurityIntegrationTest {
 @Container static PostgreSQLContainer<?> postgres=new PostgreSQLContainer<>("postgres:16-alpine");
 @DynamicPropertySource static void db(DynamicPropertyRegistry r){
  r.add("spring.datasource.url",postgres::getJdbcUrl);r.add("spring.datasource.username",postgres::getUsername);r.add("spring.datasource.password",postgres::getPassword);
 }
 @Autowired MockMvc mvc; @Autowired UserRepository users; @Autowired AccountRepository accounts; @Autowired PasswordEncoder encoder;
 @Test void registrationLoginSessionAndLogout() throws Exception {
  String email="auth-"+UUID.randomUUID()+"@test.invalid";
  String registration="{\"fullName\":\"Demo User\",\"email\":\""+email+"\",\"password\":\"StrongPass123!\"}";
  mvc.perform(post("/api/auth/register").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(registration)).andExpect(status().isCreated());
  var response=mvc.perform(post("/api/auth/login").with(csrf()).contentType(MediaType.APPLICATION_JSON)
   .content("{\"email\":\""+email+"\",\"password\":\"StrongPass123!\"}")).andExpect(status().isOk()).andReturn();
  MockHttpSession session=(MockHttpSession)response.getRequest().getSession(false);
  assertNotNull(session);
  mvc.perform(get("/api/auth/me").session(session)).andExpect(status().isOk()).andExpect(jsonPath("$.email").value(email));
  mvc.perform(post("/api/auth/logout").session(session).with(csrf())).andExpect(status().isOk());
  assertTrue(session.isInvalid(),"Logout should invalidate the session");
 }
 @Test void csrfAndAuthorizationProtectAccountsAndAdmin(){
  assertAll(
   ()->mvc.perform(post("/api/accounts").contentType(MediaType.APPLICATION_JSON).content("{\"accountType\":\"CHECKING\"}"))
       .andExpect(status().isForbidden()),
   ()->mvc.perform(get("/api/accounts")).andExpect(status().is4xxClientError()),
   ()->mvc.perform(get("/api/admin/accounts")).andExpect(status().is4xxClientError())
  );
 }
 @Test void customerCannotAccessAdminRoutesOrAnotherUsersAccount() throws Exception {
  String email="customer-"+UUID.randomUUID()+"@test.invalid";
  AppUser customer=new AppUser();customer.email=email;customer.fullName="Customer";customer.passwordHash=encoder.encode("StrongPass123!");customer=users.saveAndFlush(customer);
  var response=mvc.perform(post("/api/auth/login").with(csrf()).contentType(MediaType.APPLICATION_JSON)
   .content("{\"email\":\""+email+"\",\"password\":\"StrongPass123!\"}"))
   .andExpect(status().isOk()).andReturn();
  MockHttpSession session=(MockHttpSession)response.getRequest().getSession(false);
  AppUser owner=new AppUser();owner.email="owner-"+UUID.randomUUID()+"@test.invalid";owner.fullName="Other Customer";owner.passwordHash=encoder.encode("StrongPass123!");owner=users.saveAndFlush(owner);
  BankAccount privateAccount=new BankAccount();privateAccount.owner=owner;privateAccount.accountType="CHECKING";
  privateAccount.accountNumber="BS"+UUID.randomUUID().toString().replace("-","").substring(0,18);
  privateAccount=accounts.saveAndFlush(privateAccount);
  mvc.perform(get("/api/accounts/"+privateAccount.id).session(session)).andExpect(status().isNotFound());
  mvc.perform(get("/api/admin/accounts").session(session)).andExpect(status().isForbidden());
  mvc.perform(post("/api/accounts").session(session).contentType(MediaType.APPLICATION_JSON).content("{\"accountType\":\"CHECKING\"}"))
   .andExpect(status().isForbidden()); // CSRF required even with an authenticated session
 }
}
