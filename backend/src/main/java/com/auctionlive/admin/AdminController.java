package com.auctionlive.admin;
import java.util.*;
import java.security.Principal;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;
@RestController
@RequestMapping("/api/v1/admin")
public class AdminController {
 private final JdbcTemplate db;
 public AdminController(JdbcTemplate db){this.db=db;}
 private UUID admin(Principal p){var rows=db.queryForList("SELECT u.id FROM app_user u JOIN user_role r ON r.user_id=u.id WHERE u.email=? AND u.status='ACTIVE' AND r.role='ADMIN'",UUID.class,p.getName());if(rows.isEmpty())throw new ResponseStatusException(HttpStatus.FORBIDDEN);return rows.getFirst();}
 record Adjustment(@NotNull UUID requestId,@Min(-1000000000) @Max(1000000000) long amount,@NotBlank @Size(max=500) String reason){}
 @GetMapping("/users") public Object users(Principal p,@RequestParam(defaultValue="0") @Min(0) int offset){admin(p);return db.queryForList("SELECT id,email,status,created_at FROM app_user ORDER BY created_at DESC,id LIMIT 100 OFFSET ?",Math.max(0,offset));}
 @GetMapping("/overview") public Object overview(Principal p){admin(p);return db.queryForMap("SELECT (SELECT count(*) FROM app_user) AS users,(SELECT count(*) FROM auction_room) AS rooms,(SELECT count(*) FROM lot WHERE status='LIVE') AS live_lots,(SELECT count(*) FROM outbox_event WHERE published_at IS NULL) AS pending_events");}
 @GetMapping("/audit") public Object audit(Principal p){admin(p);return db.queryForList("SELECT id,actor_id,target_id,action,reason,created_at FROM admin_audit ORDER BY created_at DESC LIMIT 100");}
 @PostMapping("/users/{id}/credits") @Transactional public void adjust(Principal p,@PathVariable UUID id,@Valid @RequestBody Adjustment a){
 UUID actor=admin(p);if(a.amount()==0)throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Nonzero adjustment required");
 var rows=db.queryForList("SELECT id,balance,reserved FROM wallet WHERE owner_id=? FOR UPDATE",id);if(rows.isEmpty())throw new ResponseStatusException(HttpStatus.NOT_FOUND);
 var w=rows.getFirst();UUID wallet=(UUID)w.get("id");
 var previous=db.queryForList("SELECT amount FROM wallet_ledger WHERE wallet_id=? AND type='ADMIN_ADJUSTMENT' AND reference_id=?",wallet,a.requestId());
 if(!previous.isEmpty()){if(((Number)previous.getFirst().get("amount")).longValue()!=a.amount())throw new ResponseStatusException(HttpStatus.CONFLICT);return;}
 long next=Math.addExact(((Number)w.get("balance")).longValue(),a.amount());if(next<((Number)w.get("reserved")).longValue())throw new ResponseStatusException(HttpStatus.CONFLICT,"Reserved credits cannot be removed");
 db.update("UPDATE wallet SET balance=?,version=version+1 WHERE id=?",next,wallet);
 db.update("INSERT INTO wallet_ledger(id,wallet_id,amount,type,reference_id) VALUES (?,?,?,?,?)",UUID.randomUUID(),wallet,a.amount(),"ADMIN_ADJUSTMENT",a.requestId());
 db.update("INSERT INTO admin_audit(id,actor_id,target_id,action,reason) VALUES (?,?,?,?,?)",UUID.randomUUID(),actor,id,"CREDIT_ADJUSTMENT",a.reason());
 }
}
