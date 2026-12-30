package com.banksphere.controller;
import com.banksphere.dto.ApiDtos.*;
import com.banksphere.service.BankingService;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import java.util.*;
import java.time.Instant;
@RestController @RequestMapping("/api")
public class BankController {
 private final BankingService service;
 public BankController(BankingService service){this.service=service;}
 @PostMapping("/accounts") public AccountView create(Authentication a,@Valid @RequestBody NewAccount req){return service.createAccount(a.getName(),req);}
 @GetMapping("/accounts") public List<AccountView> accounts(Authentication a){return service.owned(a.getName());}
 @GetMapping("/accounts/{id}") public AccountView account(Authentication a,@PathVariable Long id){return service.one(a.getName(),id);}
 @PostMapping("/transfers") public TransferView send(Authentication a,@Valid @RequestBody NewTransfer req){return service.send(a.getName(),req);}
 @GetMapping("/transfers/{id}") public TransferView transfer(Authentication a,@PathVariable UUID id){return service.transfer(a.getName(),id);}
 @GetMapping("/transactions") public Page<TransferView> history(Authentication a,@RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size,
  @RequestParam(required=false) String reference,@RequestParam(defaultValue="ALL") String direction,
  @RequestParam(required=false) Instant from,@RequestParam(required=false) Instant to){return service.history(a.getName(),page,size,reference,direction,from,to);}
 @GetMapping("/dashboard/summary") public Map<String,Object> summary(Authentication a){return service.summary(a.getName());}
}
