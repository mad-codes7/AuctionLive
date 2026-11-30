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
@RequestMapping("/api/v1/rooms/{room}/players")
public class PlayerController {
 private final JdbcTemplate db;
 public PlayerController(JdbcTemplate db){this.db=db;}
 record PlayerInput(@NotNull UUID lotId,@NotBlank @Size(max=60) String category){}
 @PostMapping @Transactional public void assign(Principal p,@PathVariable UUID room,@Valid @RequestBody PlayerInput input){
 var rows=db.queryForList("SELECT r.id FROM auction_room r JOIN app_user u ON u.id=r.owner_id WHERE r.id=? AND u.email=? AND u.status='ACTIVE' AND r.mode='IPL' AND r.state='DRAFT' FOR UPDATE OF r",room,p.getName());
 if(rows.isEmpty())throw new ResponseStatusException(HttpStatus.FORBIDDEN);
 if(db.queryForObject("SELECT count(*) FROM lot WHERE id=? AND room_id=? AND status='QUEUED'",Long.class,input.lotId(),room)==0)throw new ResponseStatusException(HttpStatus.NOT_FOUND);
 db.update("INSERT INTO auction_player(lot_id,category) VALUES (?,?) ON CONFLICT(lot_id) DO UPDATE SET category=excluded.category",input.lotId(),input.category().trim());
 }
}
