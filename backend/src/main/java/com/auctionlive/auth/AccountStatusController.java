package com.auctionlive.auth;
import java.util.*;
import java.security.Principal;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.session.*;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;
@RestController
@RequestMapping("/api/v1/admin/users")
public class AccountStatusController {
 private final JdbcTemplate db;private final FindByIndexNameSessionRepository<? extends Session> sessions;
 public AccountStatusController(JdbcTemplate db,FindByIndexNameSessionRepository<? extends Session> sessions){this.db=db;this.sessions=sessions;}
 record Change(boolean suspended,@NotBlank @Size(max=500) String reason){}
 @PostMapping("/{id}/status") @Transactional public void status(Principal p,@PathVariable UUID id,@Valid @RequestBody Change c){var actors=db.queryForList("SELECT u.id FROM app_user u JOIN user_role r ON r.user_id=u.id WHERE u.email=? AND u.status='ACTIVE' AND r.role='ADMIN'",UUID.class,p.getName());if(actors.isEmpty()||actors.getFirst().equals(id))throw new ResponseStatusException(HttpStatus.FORBIDDEN);var emails=db.queryForList("UPDATE app_user SET status=? WHERE id=? RETURNING email",String.class,c.suspended()?"SUSPENDED":"ACTIVE",id);if(emails.isEmpty())throw new ResponseStatusException(HttpStatus.NOT_FOUND);db.update("INSERT INTO admin_audit(id,actor_id,target_id,action,reason) VALUES (?,?,?,?,?)",UUID.randomUUID(),actors.getFirst(),id,c.suspended()?"SUSPEND":"REACTIVATE",c.reason());org.springframework.transaction.support.TransactionSynchronizationManager.registerSynchronization(new org.springframework.transaction.support.TransactionSynchronization(){public void afterCommit(){sessions.findByPrincipalName(emails.getFirst()).keySet().forEach(sessions::deleteById);}});}
}
