package com.auctionlive.auth;
import java.util.*;
import java.security.Principal;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.session.FindByIndexNameSessionRepository;
import org.springframework.session.Session;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;
@RestController
@RequestMapping("/api/v1/me/password")
public class PasswordController {
 private final JdbcTemplate db;private final PasswordEncoder encoder;private final AuthRateLimiter limiter;private final FindByIndexNameSessionRepository<? extends Session> sessions;
 public PasswordController(JdbcTemplate db,PasswordEncoder encoder,AuthRateLimiter limiter,FindByIndexNameSessionRepository<? extends Session> sessions){this.db=db;this.encoder=encoder;this.limiter=limiter;this.sessions=sessions;}
 record Change(@NotBlank @Size(min=10,max=72) String currentPassword,@NotBlank @Size(min=10,max=72) String newPassword){}
 @PostMapping @Transactional public void change(Principal p,@Valid @RequestBody Change c,HttpServletRequest req){
 limiter.check("password-change",p.getName(),5,300);
 if(c.newPassword().getBytes(java.nio.charset.StandardCharsets.UTF_8).length>72||c.currentPassword().getBytes(java.nio.charset.StandardCharsets.UTF_8).length>72)throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
 var rows=db.queryForList("SELECT password_hash FROM app_user WHERE email=? AND status='ACTIVE' FOR UPDATE",String.class,p.getName());
 if(rows.isEmpty()||!encoder.matches(c.currentPassword(),rows.getFirst()))throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Invalid current password");
 db.update("UPDATE app_user SET password_hash=? WHERE email=?",encoder.encode(c.newPassword()),p.getName());
 String name=p.getName();var session=req.getSession(false);if(session!=null)session.invalidate();SecurityContextHolder.clearContext();
 org.springframework.transaction.support.TransactionSynchronizationManager.registerSynchronization(new org.springframework.transaction.support.TransactionSynchronization(){@Override public void afterCommit(){sessions.findByPrincipalName(name).keySet().forEach(sessions::deleteById);}});
 }
}
