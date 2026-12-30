package com.banksphere.controller;
import com.banksphere.dto.ApiDtos.*;
import com.banksphere.service.BankingService;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import java.util.*;
@RestController @RequestMapping("/api/admin")
public class AdminController {
 private final BankingService service;
 public AdminController(BankingService service){this.service=service;}
 @GetMapping("/accounts") public List<Map<String,Object>> accounts(){return service.adminAccounts();}
 @GetMapping("/audits") public Page<Map<String,Object>> audits(@RequestParam(defaultValue="0") int page){return service.adminAudits(page);}
 @PostMapping("/accounts/{id}/demo-fund") public AccountView demoFund(Authentication a,@PathVariable Long id,@Valid @RequestBody Funding req){return service.fundDemo(a.getName(),id,req);}
}
