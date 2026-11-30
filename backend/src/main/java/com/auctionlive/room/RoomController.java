package com.auctionlive.room;
import java.util.*;
import java.security.*;
import java.nio.charset.StandardCharsets;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;
@RestController
@RequestMapping("/api/v1/rooms")
public class RoomController {
 private final JdbcTemplate db;
 public RoomController(JdbcTemplate db){this.db=db;}
 public enum Mode {ENGLISH,IPL,DUTCH,REVERSE,SEALED,VICKREY,SILENT,MULTI_UNIT}
 public enum Visibility {PUBLIC,PRIVATE}
 public record CreateRoom(@NotBlank @Size(max=160) String title,@NotNull Mode mode,@NotNull Visibility visibility,@Min(2) @Max(500) int participantLimit){}
 public record Join(@Size(max=128) String inviteCode,boolean spectator,@Size(max=72) String password){}
 public record LotInput(@NotBlank @Size(max=160) String title,@NotNull @Size(max=4000) String description,@Min(1) @Max(1000000000000L) long basePrice,@Min(0) @Max(1000000000000L) long reserve,@Min(1) @Max(1000000000000L) long increment,@Min(1) @Max(1000) int quantity,@Min(10) @Max(86400) int durationSeconds,@Size(max=60) String playerCategory){}
 private UUID user(Principal p){return db.queryForObject("SELECT id FROM app_user WHERE email=? AND status='ACTIVE'",UUID.class,p.getName());}
 private ResponseStatusException error(HttpStatus status,String msg){return new ResponseStatusException(status,msg);}
 private String hash(String s){try{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8)));}catch(NoSuchAlgorithmException e){throw new IllegalStateException(e);}}
 private Map<String,Object> room(UUID id,boolean lock){var rows=db.queryForList("SELECT * FROM auction_room WHERE id=?"+(lock?" FOR UPDATE":""),id);if(rows.isEmpty())throw error(HttpStatus.NOT_FOUND,"Room not found");return rows.getFirst();}
 private void member(UUID id,UUID u){if(db.queryForObject("SELECT count(*) FROM room_member WHERE room_id=? AND user_id=?",Long.class,id,u)==0)throw error(HttpStatus.FORBIDDEN,"Join room first");}
 private void owner(Map<String,Object> r,UUID u){if(!u.equals(r.get("owner_id")))throw error(HttpStatus.FORBIDDEN,"Owner required");}
 private void draft(Map<String,Object> r){if(!"DRAFT".equals(r.get("state")))throw error(HttpStatus.CONFLICT,"Draft required");}
 @GetMapping public List<Map<String,Object>> list(Principal p,@RequestParam(defaultValue="") @Size(max=160) String search){
 return db.queryForList("SELECT r.id,r.title,r.mode,r.visibility,r.state,r.participant_limit,r.created_at,r.category,r.scheduled_at FROM auction_room r WHERE r.mode='IPL' AND (r.visibility='PUBLIC' OR EXISTS(SELECT 1 FROM room_member m WHERE m.room_id=r.id AND m.user_id=?)) AND (lower(r.title) LIKE ('%' || lower(?) || '%')) ORDER BY r.created_at DESC LIMIT 100",user(p),search.isEmpty()?"":search);
 }
 @PostMapping @ResponseStatus(HttpStatus.CREATED) @Transactional public Map<String,Object> create(Principal p,@Valid @RequestBody CreateRoom input){
 UUID u=user(p),id=UUID.randomUUID();
 if(input.mode()!=Mode.IPL)throw error(HttpStatus.BAD_REQUEST,"AuctionLive supports IPL auctions only");
 if(db.queryForObject("SELECT count(*) FROM user_role WHERE user_id=? AND role=\'AUCTIONEER\'",Long.class,u)==0)throw error(HttpStatus.FORBIDDEN,"Auctioneer required");String code=null;
 if(input.visibility()==Visibility.PRIVATE){byte[] bytes=new byte[24];new SecureRandom().nextBytes(bytes);code=Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);}
 db.update("INSERT INTO auction_room(id,owner_id,title,mode,visibility,invite_hash,participant_limit) VALUES (?,?,?,?,?,?,?)",id,u,input.title().trim(),input.mode().name(),input.visibility().name(),code==null?null:hash(code),input.participantLimit());
 db.update("INSERT INTO room_member(room_id,user_id,role) VALUES (?,?,'OWNER')",id,u);
 Map<String,Object> out=new HashMap<>();out.put("id",id);if(code!=null)out.put("inviteCode",code);return out;
 }
 @PostMapping("/{id}/join") @Transactional public Map<String,String> join(Principal p,@PathVariable UUID id,@Valid @RequestBody Join input){
 UUID u=user(p);var r=room(id,true);var roles=db.queryForList("SELECT role FROM room_member WHERE room_id=? AND user_id=?",String.class,id,u);
 if(db.queryForObject("SELECT count(*) FROM room_ban WHERE room_id=? AND user_id=?",Long.class,id,u)>0)throw error(HttpStatus.FORBIDDEN,"Access removed");
 if(!roles.isEmpty()){
   String role=roles.getFirst();
   if("IPL".equals(r.get("mode")) && "DRAFT".equals(r.get("state"))
       && "SPECTATOR".equals(role) && !input.spectator()){
     db.update("UPDATE room_member SET role='BIDDER' WHERE room_id=? AND user_id=?",id,u);
     role="BIDDER";
   }
   return Map.of("role",role);
 }
 if("PRIVATE".equals(r.get("visibility"))&&(input.inviteCode()==null||!hash(input.inviteCode()).equals(r.get("invite_hash"))))throw error(HttpStatus.FORBIDDEN,"Invalid invitation");
 if(r.get("password_hash")!=null&&(input.password()==null||input.password().getBytes(StandardCharsets.UTF_8).length>72||!new org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder().matches(input.password(),(String)r.get("password_hash"))))throw error(HttpStatus.FORBIDDEN,"Invalid room password");
 if(!Set.of("DRAFT","SCHEDULED","LOBBY","LIVE","PAUSED").contains(r.get("state")))throw error(HttpStatus.CONFLICT,"Room closed");
 if(db.queryForObject("SELECT count(*) FROM room_member WHERE room_id=?",Long.class,id)>=(Integer)r.get("participant_limit"))throw error(HttpStatus.CONFLICT,"Room full");
 String role=input.spectator()?"SPECTATOR":"BIDDER";db.update("INSERT INTO room_member(room_id,user_id,role) VALUES (?,?,?)",id,u,role);return Map.of("role",role);
 }
 @GetMapping("/{id}") public Map<String,Object> get(Principal p,@PathVariable UUID id){member(id,user(p));var r=room(id,false);r.remove("invite_hash");r.remove("password_hash");return r;}
 @GetMapping("/{id}/lots") public List<Map<String,Object>> lots(Principal p,@PathVariable UUID id){member(id,user(p));return db.queryForList("SELECT * FROM lot WHERE room_id=? ORDER BY queue_position,created_at,id",id);}
 @PostMapping("/{id}/lots") @ResponseStatus(HttpStatus.CREATED) @Transactional public Map<String,UUID> add(Principal p,@PathVariable UUID id,@Valid @RequestBody LotInput in){var r=room(id,true);owner(r,user(p));draft(r);UUID lot=UUID.randomUUID();db.update("INSERT INTO lot(id,room_id,title,description,base_price,reserve,increment,quantity,duration_seconds) VALUES (?,?,?,?,?,?,?,?,?)",lot,id,in.title(),in.description(),in.basePrice(),in.reserve(),in.increment(),in.quantity(),in.durationSeconds());
 if ("IPL".equals(r.get("mode")) && in.playerCategory()!=null && !in.playerCategory().isBlank()) {
   db.update("INSERT INTO auction_player(lot_id,category) VALUES (?,?)",lot,in.playerCategory().trim());
 }
 return Map.of("id",lot);}
 @DeleteMapping("/{id}/lots/{lotId}") @ResponseStatus(HttpStatus.NO_CONTENT) @Transactional public void delete(Principal p,@PathVariable UUID id,@PathVariable UUID lotId){var r=room(id,true);owner(r,user(p));draft(r);db.update("DELETE FROM auto_bid WHERE lot_id IN (SELECT id FROM lot WHERE id=? AND room_id=? AND status='QUEUED')",lotId,id);db.update("DELETE FROM auction_player WHERE lot_id IN (SELECT id FROM lot WHERE id=? AND room_id=? AND status='QUEUED')",lotId,id);if(db.update("DELETE FROM lot WHERE id=? AND room_id=? AND status='QUEUED'",lotId,id)!=1)throw error(HttpStatus.NOT_FOUND,"Lot not found");}
}
