package com.auctionlive.room;
import java.util.*;
import java.security.Principal;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;
@RestController
@RequestMapping("/api/v1/rooms")
public class SnapshotController {
 private final JdbcTemplate db;
 public SnapshotController(JdbcTemplate db){this.db=db;}
 @GetMapping("/{id}/snapshot") @Transactional(readOnly=true,isolation=org.springframework.transaction.annotation.Isolation.REPEATABLE_READ)
 public Map<String,Object> snapshot(Principal p,@PathVariable UUID id){
 var roles=db.queryForList("SELECT m.role FROM room_member m JOIN app_user u ON u.id=m.user_id WHERE m.room_id=? AND u.email=? AND u.status='ACTIVE'",String.class,id,p.getName());
 if(roles.isEmpty())throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Membership required");
 var room=db.queryForMap("SELECT id,title,mode,visibility,state,version FROM auction_room WHERE id=?",id);
 var lots=db.queryForList("SELECT id,title,description,status,base_price,increment,deadline,paused_remaining_ms,CASE WHEN ? IN ('SEALED','VICKREY') AND status='LIVE' THEN NULL WHEN ?='DUTCH' AND status='LIVE' THEN greatest(reserve,base_price-increment*floor(extract(epoch from (clock_timestamp()-started_at))/5)::bigint) ELSE current_price END AS current_price FROM lot WHERE room_id=? ORDER BY queue_position,created_at,id",room.get("mode"),room.get("mode"),id);
 var history=new HashMap<String,Object>();
 if("ENGLISH".equals(room.get("mode")))for(var lot:lots)history.put(lot.get("id").toString(),db.queryForList("SELECT sequence,amount,created_at FROM bid WHERE lot_id=? ORDER BY sequence DESC LIMIT 20",lot.get("id")));
 var results=new HashMap<String,Object>();
 for(var lot:lots)if(Set.of("SOLD","UNSOLD").contains(lot.get("status")))results.put(lot.get("id").toString(),db.queryForList("SELECT price, user_id=(SELECT id FROM app_user WHERE email=?) AS yours FROM settlement_winner WHERE lot_id=? ORDER BY price DESC,user_id",p.getName(),lot.get("id")));
 var teams=db.queryForList("SELECT t.id,t.name,t.purse,t.reserved,count(tp.lot_id) AS squad_size FROM auction_team t LEFT JOIN team_player tp ON tp.team_id=t.id WHERE t.room_id=? GROUP BY t.id ORDER BY t.name",id);
 return Map.of("teams",teams,"results",results,"bids",history,"room",room,"lots",lots,"role",roles.getFirst(),"version",room.get("version"),"serverTime",db.queryForObject("SELECT clock_timestamp()",(rs,n)->rs.getObject(1,java.time.OffsetDateTime.class)).toString());
 }
}
