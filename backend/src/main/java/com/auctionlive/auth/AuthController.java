package com.auctionlive.auth;
import java.util.*;
import jakarta.servlet.http.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.http.*;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
@RestController
@RequestMapping("/api/v1")
public class AuthController {
 private final AccountService accounts; private final HttpSessionSecurityContextRepository contexts;
 public AuthController(AccountService accounts,HttpSessionSecurityContextRepository contexts){this.accounts=accounts;this.contexts=contexts;}
 public record Credentials(@NotBlank @Email @Size(max=254) String email,@NotBlank @Size(min=10,max=72) String password){}
 private String email(Credentials c){return c.email().trim().toLowerCase(Locale.ROOT);}
 @GetMapping("/auth/csrf") public Map<String,String> csrf(CsrfToken token){return Map.of("token",token.getToken(),"headerName",token.getHeaderName());}
 @PostMapping("/auth/register") @ResponseStatus(HttpStatus.CREATED) public void register(@Valid @RequestBody Credentials c){
 if(c.password().getBytes(java.nio.charset.StandardCharsets.UTF_8).length>72)throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Password too long");
 accounts.register(email(c),c.password());
 }
 @PostMapping("/auth/login") public Map<String,String> login(@Valid @RequestBody Credentials c,HttpServletRequest req,HttpServletResponse res){
 if(c.password().getBytes(java.nio.charset.StandardCharsets.UTF_8).length>72 || !accounts.authenticate(email(c),c.password()))throw new ResponseStatusException(HttpStatus.UNAUTHORIZED,"Invalid credentials");
 req.getSession(true);req.changeSessionId();
 var context=SecurityContextHolder.createEmptyContext();
 context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(email(c),null,List.of(new SimpleGrantedAuthority("ROLE_USER"))));
 SecurityContextHolder.setContext(context);contexts.saveContext(context,req,res);
 return Map.of("email",email(c));
 }
 @GetMapping("/me") public Map<String,String> me(java.security.Principal principal){return Map.of("email",principal.getName());}
 @GetMapping("/wallet") public Map<String,Object> wallet(java.security.Principal principal){return accounts.wallet(principal.getName());}
}
