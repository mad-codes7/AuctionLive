package com.auctionlive.auth;
import java.util.*;
import java.security.*;
import java.nio.charset.StandardCharsets;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.session.*;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
@RestController
@RequestMapping("/api/v1")
public class RecoveryController {
 private static final Logger log=LoggerFactory.getLogger(RecoveryController.class);
 private final JdbcTemplate db;private final JavaMailSender mail;private final PasswordEncoder encoder;private final AuthRateLimiter limiter;private final FindByIndexNameSessionRepository<? extends Session> sessions;private final String origin;
 public RecoveryController(JdbcTemplate db,JavaMailSender mail,PasswordEncoder encoder,AuthRateLimiter limiter,FindByIndexNameSessionRepository<? extends Session> sessions,@Value("${auctionlive.public-origin:http://localhost:8080}") String origin){this.db=db;this.mail=mail;this.encoder=encoder;this.limiter=limiter;this.sessions=sessions;this.origin=origin;}
 record Email(@NotBlank @jakarta.validation.constraints.Email @Size(max=254) String email){}
 record Token(@NotBlank @Size(max=100) String token){}
 record Reset(@NotBlank @Size(max=100) String token,@NotBlank @Size(min=10,max=72) String password){}
 record Profile(@NotBlank @Size(max=80) String displayName){}
 @Value("${auctionlive.mail-from:no-reply@auctionlive.local}") private String mailFrom;
 private String hash(String token){try{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8)));}catch(NoSuchAlgorithmException e){throw new IllegalStateException(e);}}
 private void issue(Email input,String purpose,HttpServletRequest req){
 String email=input.email().trim().toLowerCase(Locale.ROOT);limiter.check("mail-network",req.getRemoteAddr(),30,3600);limiter.check("mail-"+purpose,email,3,3600);
 var users=db.queryForList("SELECT id FROM app_user WHERE email=? AND status='ACTIVE' AND (?='RESET' OR NOT email_verified) FOR UPDATE",UUID.class,email,purpose);if(users.isEmpty())return;
 UUID user=users.getFirst();byte[] random=new byte[32];new SecureRandom().nextBytes(random);String token=Base64.getUrlEncoder().withoutPadding().encodeToString(random);
 db.update("DELETE FROM account_token WHERE user_id=? AND purpose=?",user,purpose);
 db.update("INSERT INTO account_token(token_hash,user_id,purpose,expires_at) VALUES (?,?,?,clock_timestamp()+interval '30 minutes')",hash(token),user,purpose);
 var msg=new SimpleMailMessage();msg.setFrom(mailFrom);msg.setTo(email);msg.setSubject("AuctionLive "+purpose);msg.setText(origin+"/#"+purpose.toLowerCase(Locale.ROOT)+"="+token);try{mail.send(msg);}catch(org.springframework.mail.MailException ex){log.error("AuctionLive email delivery failed: {}",ex.getMessage(),ex);throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,"Email delivery temporarily unavailable");}
 }
 @PostMapping("/auth/verification/request") @Transactional public void verification(@Valid @RequestBody Email e,HttpServletRequest req){issue(e,"VERIFY",req);}
 @PostMapping("/auth/recovery/request") @Transactional public void recovery(@Valid @RequestBody Email e,HttpServletRequest req){issue(e,"RESET",req);}
 private UUID consume(String token,String purpose){var rows=db.queryForList("DELETE FROM account_token WHERE token_hash=? AND purpose=? AND expires_at>clock_timestamp() RETURNING user_id",UUID.class,hash(token),purpose);if(rows.isEmpty())throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Invalid or expired token");return rows.getFirst();}
 @PostMapping("/auth/verification/confirm") @Transactional public void verify(@Valid @RequestBody Token t){db.update("UPDATE app_user SET email_verified=true WHERE id=? AND status='ACTIVE'",consume(t.token(),"VERIFY"));}
 @PostMapping("/auth/recovery/confirm") @Transactional public void reset(@Valid @RequestBody Reset r){if(r.password().getBytes(StandardCharsets.UTF_8).length>72)throw new ResponseStatusException(HttpStatus.BAD_REQUEST);UUID u=consume(r.token(),"RESET");var emails=db.queryForList("UPDATE app_user SET password_hash=? WHERE id=? AND status='ACTIVE' RETURNING email",String.class,encoder.encode(r.password()),u);if(emails.isEmpty())throw new ResponseStatusException(HttpStatus.BAD_REQUEST);String email=emails.getFirst();org.springframework.transaction.support.TransactionSynchronizationManager.registerSynchronization(new org.springframework.transaction.support.TransactionSynchronization(){public void afterCommit(){sessions.findByPrincipalName(email).keySet().forEach(sessions::deleteById);}});}
 @GetMapping("/me/profile") public Object profile(Principal p){return db.queryForMap("SELECT email,display_name,email_verified FROM app_user WHERE email=? AND status='ACTIVE'",p.getName());}
 @PostMapping("/me/profile") public void profile(Principal p,@Valid @RequestBody Profile input){db.update("UPDATE app_user SET display_name=? WHERE email=? AND status='ACTIVE'",input.displayName().trim(),p.getName());}
}
