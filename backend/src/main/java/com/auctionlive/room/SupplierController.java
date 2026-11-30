package com.auctionlive.room;
import java.util.UUID;
import java.security.Principal;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;
@RestController
@RequestMapping("/api/v1/rooms/{id}/suppliers")
public class SupplierController {
 private final JdbcTemplate db;
 public SupplierController(JdbcTemplate db){this.db=db;}
 @PostMapping("/{userId}") @Transactional public void qualify(Principal p,@PathVariable UUID id,@PathVariable UUID userId){
 var rows=db.queryForList("SELECT r.id FROM auction_room r JOIN app_user u ON u.id=r.owner_id WHERE r.id=? AND u.email=? AND u.status='ACTIVE' AND r.mode='REVERSE' AND r.state='DRAFT' FOR UPDATE OF r",id,p.getName());
 if(rows.isEmpty())throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Draft reverse room owner required");
 if(db.queryForObject("SELECT count(*) FROM room_member WHERE room_id=? AND user_id=? AND role='BIDDER'",Long.class,id,userId)==0)throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Bidder membership required");
 db.update("INSERT INTO supplier_qualification(room_id,user_id) VALUES (?,?) ON CONFLICT DO NOTHING",id,userId);
 }
 @GetMapping public Object list(Principal p,@PathVariable UUID id){
 if(db.queryForObject("SELECT count(*) FROM auction_room r JOIN app_user u ON u.id=r.owner_id WHERE r.id=? AND u.email=? AND u.status='ACTIVE'",Long.class,id,p.getName())==0)throw new ResponseStatusException(HttpStatus.FORBIDDEN);
 return db.queryForList("SELECT m.user_id,u.email,(q.user_id IS NOT NULL) AS qualified FROM room_member m JOIN app_user u ON u.id=m.user_id LEFT JOIN supplier_qualification q ON q.room_id=m.room_id AND q.user_id=m.user_id WHERE m.room_id=? AND m.role='BIDDER'",id);
 }
}
