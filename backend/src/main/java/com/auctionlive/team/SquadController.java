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
@RequestMapping("/api/v1/rooms/{room}/squads")
public class SquadController {
 private final JdbcTemplate db;
 public SquadController(JdbcTemplate db){this.db=db;}
 record Limit(@NotBlank @Size(max=60) String category,@Min(1) @Max(100) int maxPlayers){}
 @PostMapping("/limits") @Transactional public void limit(Principal p,@PathVariable UUID room,@Valid @RequestBody Limit input){
 if(db.queryForList("SELECT r.id FROM auction_room r JOIN app_user u ON u.id=r.owner_id WHERE r.id=? AND u.email=? AND u.status='ACTIVE' AND r.mode='IPL' AND r.state='DRAFT' FOR UPDATE OF r",room,p.getName()).isEmpty())throw new ResponseStatusException(HttpStatus.FORBIDDEN);
 db.update("INSERT INTO squad_category_limit(room_id,category,max_players) VALUES (?,?,?) ON CONFLICT(room_id,category) DO UPDATE SET max_players=excluded.max_players",room,input.category().trim(),input.maxPlayers());
 }
 @GetMapping public Object squads(Principal p,@PathVariable UUID room){
 if(db.queryForObject("SELECT count(*) FROM room_member m JOIN app_user u ON u.id=m.user_id WHERE m.room_id=? AND u.email=? AND u.status='ACTIVE'",Long.class,room,p.getName())==0)throw new ResponseStatusException(HttpStatus.FORBIDDEN);
 return db.queryForList("SELECT t.name AS team,t.manager_name,l.title AS player,ap.category,ap.nationality,tp.price FROM team_player tp JOIN auction_team t ON t.id=tp.team_id JOIN lot l ON l.id=tp.lot_id JOIN auction_player ap ON ap.lot_id=l.id WHERE t.room_id=? ORDER BY t.name,l.title",room);
 }
}
