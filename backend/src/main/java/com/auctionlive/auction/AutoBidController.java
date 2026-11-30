package com.auctionlive.auction;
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
@RequestMapping("/api/v1/rooms/{room}/lots/{lot}/auto-bid")
public class AutoBidController {
 private final JdbcTemplate db;
 public AutoBidController(JdbcTemplate db){this.db=db;}
 record Limit(@Min(1) @Max(1000000000000L) long maxAmount){}
 private UUID user(Principal p,UUID room,UUID lot){var rows=db.queryForList("SELECT u.id FROM app_user u JOIN room_member m ON m.user_id=u.id JOIN lot l ON l.room_id=m.room_id JOIN auction_room r ON r.id=m.room_id WHERE u.email=? AND u.status='ACTIVE' AND m.role='BIDDER' AND m.room_id=? AND l.id=? AND r.mode IN ('ENGLISH','SILENT')",UUID.class,p.getName(),room,lot);if(rows.isEmpty())throw new ResponseStatusException(HttpStatus.FORBIDDEN);return rows.getFirst();}
 @GetMapping public Object get(Principal p,@PathVariable UUID room,@PathVariable UUID lot){return db.queryForList("SELECT max_amount FROM auto_bid WHERE lot_id=? AND user_id=?",lot,user(p,room,lot));}
 @PostMapping @Transactional public void set(Principal p,@PathVariable UUID room,@PathVariable UUID lot,@Valid @RequestBody Limit limit){UUID u=user(p,room,lot);db.queryForList("SELECT id FROM auction_room WHERE id=? FOR UPDATE",room);if(db.queryForObject("SELECT count(*) FROM lot WHERE id=? AND status IN ('QUEUED','LIVE')",Long.class,lot)==0)throw new ResponseStatusException(HttpStatus.CONFLICT);db.update("INSERT INTO auto_bid(lot_id,user_id,max_amount) VALUES (?,?,?) ON CONFLICT(lot_id,user_id) DO UPDATE SET max_amount=excluded.max_amount,created_at=clock_timestamp()",lot,u,limit.maxAmount());}
 @DeleteMapping @Transactional public void remove(Principal p,@PathVariable UUID room,@PathVariable UUID lot){UUID u=user(p,room,lot);db.queryForList("SELECT id FROM auction_room WHERE id=? FOR UPDATE",room);db.update("DELETE FROM auto_bid WHERE lot_id=? AND user_id=?",lot,u);}
}
