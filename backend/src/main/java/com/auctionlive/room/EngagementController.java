package com.auctionlive.room;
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
@RequestMapping("/api/v1/rooms")
public class EngagementController {
 private final JdbcTemplate db;
 public EngagementController(JdbcTemplate db){this.db=db;}
 private UUID user(Principal p){var rows=db.queryForList("SELECT id FROM app_user WHERE email=? AND status='ACTIVE'",UUID.class,p.getName());if(rows.isEmpty())throw new ResponseStatusException(HttpStatus.FORBIDDEN);return rows.getFirst();}
 private String role(UUID room,UUID user){var roles=db.queryForList("SELECT role FROM room_member WHERE room_id=? AND user_id=?",String.class,room,user);if(roles.isEmpty())throw new ResponseStatusException(HttpStatus.FORBIDDEN);return roles.getFirst();}
 record Sniping(@Min(0) @Max(120) int window,@Min(0) @Max(120) int extension,@Min(0) @Max(20) int limit){}
 record Message(@NotBlank @Size(max=1000) String body,boolean announcement){}
 @PostMapping("/{room}/anti-sniping") @Transactional public void configure(Principal p,@PathVariable UUID room,@Valid @RequestBody Sniping s){
 if(db.update("UPDATE auction_room SET sniping_window=?,extension_seconds=?,extension_limit=? WHERE id=? AND owner_id=? AND state='DRAFT' AND mode IN ('ENGLISH','SILENT','IPL')",s.window(),s.extension(),s.limit(),room,user(p))!=1)throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Compatible draft room owner required");
 }
 @GetMapping("/{room}/chat") public Object chat(Principal p,@PathVariable UUID room,@RequestParam(defaultValue="0") long after){role(room,user(p));return db.queryForList("SELECT id,body,announcement,created_at FROM room_chat WHERE room_id=? AND id>? ORDER BY id LIMIT 100",room,after);}
 @PostMapping("/{room}/chat") @Transactional public void send(Principal p,@PathVariable UUID room,@Valid @RequestBody Message m){UUID u=user(p);String role=role(room,u);if(m.announcement()&&!"OWNER".equals(role))throw new ResponseStatusException(HttpStatus.FORBIDDEN);db.queryForList("SELECT id FROM app_user WHERE id=? FOR UPDATE",u);if(db.queryForObject("SELECT count(*) FROM room_chat WHERE user_id=? AND created_at>clock_timestamp()-interval '1 minute'",Long.class,u)>=20)throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS);db.update("INSERT INTO room_chat(room_id,user_id,body,announcement) VALUES (?,?,?,?)",room,u,m.body().trim(),m.announcement());}
 @PostMapping("/{room}/watch") public void watch(Principal p,@PathVariable UUID room){UUID u=user(p);role(room,u);db.update("INSERT INTO room_watch(user_id,room_id) VALUES (?,?) ON CONFLICT DO NOTHING",u,room);}
 @DeleteMapping("/{room}/watch") public void unwatch(Principal p,@PathVariable UUID room){db.update("DELETE FROM room_watch WHERE user_id=? AND room_id=?",user(p),room);}
 @GetMapping("/watchlist") public Object watchlist(Principal p){return db.queryForList("SELECT r.id,r.title,r.mode,r.state FROM room_watch w JOIN auction_room r ON r.id=w.room_id JOIN room_member m ON m.room_id=r.id AND m.user_id=w.user_id WHERE w.user_id=?",user(p));}
 @GetMapping("/notifications") public Object notifications(Principal p){return db.queryForList("SELECT id,room_id,lot_id,kind,created_at,read_at FROM auction_notification WHERE user_id=? ORDER BY created_at DESC LIMIT 100",user(p));}
 @PostMapping("/notifications/{id}/read") public void read(Principal p,@PathVariable UUID id){db.update("UPDATE auction_notification SET read_at=coalesce(read_at,clock_timestamp()) WHERE id=? AND user_id=?",id,user(p));}
}
