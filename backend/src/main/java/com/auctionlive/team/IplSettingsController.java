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
@RequestMapping("/api/v1/rooms/{room}/ipl")
public class IplSettingsController {
 private final JdbcTemplate db;
 public IplSettingsController(JdbcTemplate db){this.db=db;}
 private void owner(UUID room,Principal p){if(db.queryForList("SELECT r.id FROM auction_room r JOIN app_user u ON u.id=r.owner_id WHERE r.id=? AND u.email=? AND u.status='ACTIVE' AND r.mode='IPL' AND r.state='DRAFT' FOR UPDATE OF r",room,p.getName()).isEmpty())throw new ResponseStatusException(HttpStatus.FORBIDDEN);}
 record Rules(@Min(0) @Max(100) int minimum,@Min(1) @Max(100) int maximum,@Min(0) @Max(86400) int acceleratedSeconds){}
 @PostMapping("/rules") @Transactional public void rules(@PathVariable UUID room,Principal p,@Valid @RequestBody Rules r){owner(room,p);if(r.minimum()>r.maximum()||(r.acceleratedSeconds()>0&&r.acceleratedSeconds()<10))throw new ResponseStatusException(HttpStatus.BAD_REQUEST);db.update("UPDATE auction_room SET squad_min=?,squad_max=?,accelerated_seconds=? WHERE id=?",r.minimum(),r.maximum(),r.acceleratedSeconds(),room);}
 record Stats(@NotBlank @Size(max=2000) String text){}
 @PostMapping("/players/{lot}/stats") @Transactional public void stats(@PathVariable UUID room,@PathVariable UUID lot,Principal p,@Valid @RequestBody Stats s){owner(room,p);if(db.update("UPDATE auction_player SET stats=jsonb_build_object('summary',?::text) WHERE lot_id=? AND EXISTS(SELECT 1 FROM lot WHERE id=? AND room_id=?)",s.text(),lot,lot,room)!=1)throw new ResponseStatusException(HttpStatus.NOT_FOUND);}
}
