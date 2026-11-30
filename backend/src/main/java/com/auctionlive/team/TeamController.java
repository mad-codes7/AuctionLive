package com.auctionlive.team;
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
@RequestMapping("/api/v1/rooms/{room}/teams")
public class TeamController {
 private final JdbcTemplate db;
 public TeamController(JdbcTemplate db){this.db=db;}
 record TeamInput(@NotNull UUID ownerId,@NotBlank @Size(max=100) String name,@Min(1) @Max(1000000000000L) long purse){}
 @PostMapping @Transactional public Map<String,UUID> create(Principal p,@PathVariable UUID room,@Valid @RequestBody TeamInput input){
 var rows=db.queryForList("SELECT r.id FROM auction_room r JOIN app_user u ON u.id=r.owner_id WHERE r.id=? AND u.email=? AND u.status='ACTIVE' AND r.mode='IPL' AND r.state='DRAFT' FOR UPDATE OF r",room,p.getName());
 if(rows.isEmpty())throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Draft IPL room owner required");
 if(db.queryForObject("SELECT count(*) FROM room_member WHERE room_id=? AND user_id=? AND role='BIDDER'",Long.class,room,input.ownerId())==0)throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Bidder membership required");
 if(db.queryForObject("SELECT count(*) FROM auction_team WHERE room_id=? AND owner_id=?",Long.class,room,input.ownerId())>0)throw new ResponseStatusException(HttpStatus.CONFLICT,"This bidder already owns a team");
 if(db.queryForObject("SELECT count(*) FROM auction_team WHERE room_id=? AND name=?",Long.class,room,input.name().trim())>0)throw new ResponseStatusException(HttpStatus.CONFLICT,"Team name already in use");
 UUID id=UUID.randomUUID();db.update("INSERT INTO auction_team(id,room_id,owner_id,name,purse) VALUES (?,?,?,?,?)",id,room,input.ownerId(),input.name().trim(),input.purse());return Map.of("id",id);
 }
 @GetMapping public Object list(Principal p,@PathVariable UUID room){
 if(db.queryForObject("SELECT count(*) FROM room_member m JOIN app_user u ON u.id=m.user_id WHERE m.room_id=? AND u.email=? AND u.status='ACTIVE'",Long.class,room,p.getName())==0)throw new ResponseStatusException(HttpStatus.FORBIDDEN);
 return db.queryForList("SELECT t.id,t.name,t.manager_name,t.purse,t.reserved,count(tp.lot_id) AS squad_size,(u.email LIKE 'iplbot+%@auctionlive.internal') AS bot FROM auction_team t JOIN app_user u ON u.id=t.owner_id LEFT JOIN team_player tp ON tp.team_id=t.id WHERE t.room_id=? GROUP BY t.id,u.email ORDER BY t.name",room);
 }
}
