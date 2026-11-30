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
 var lots=db.queryForList("SELECT l.id,l.title,l.description,l.status,l.base_price,l.increment,l.deadline,l.paused_remaining_ms,ap.category AS player_category,ap.stats->>'summary' AS player_stats,CASE WHEN ? IN ('SEALED','VICKREY') AND status='LIVE' THEN NULL WHEN ?='DUTCH' AND status='LIVE' THEN greatest(reserve,base_price-increment*floor(extract(epoch from (clock_timestamp()-started_at))/5)::bigint) ELSE current_price END AS current_price FROM lot l LEFT JOIN auction_player ap ON ap.lot_id=l.id WHERE l.room_id=? ORDER BY l.queue_position,l.created_at,l.id",room.get("mode"),room.get("mode"),id);
 var history=new HashMap<String,Object>();
 if(Set.of("ENGLISH","IPL").contains(room.get("mode")))for(var lot:lots)history.put(lot.get("id").toString(),db.queryForList("SELECT b.sequence,b.amount,b.bidder_id,b.created_at,(SELECT t.name FROM auction_team t WHERE t.room_id=? AND t.owner_id=b.bidder_id) AS team FROM bid b WHERE b.lot_id=? ORDER BY b.sequence DESC LIMIT 20",id,lot.get("id")));
 var results=new HashMap<String,Object>();
 for(var lot:lots)if(Set.of("SOLD","UNSOLD").contains(lot.get("status")))results.put(lot.get("id").toString(),db.queryForList("SELECT sw.price,sw.user_id=(SELECT id FROM app_user WHERE email=?) AS yours,t.name AS team FROM settlement_winner sw LEFT JOIN auction_team t ON t.room_id=? AND t.owner_id=sw.user_id WHERE sw.lot_id=? ORDER BY sw.price DESC,sw.user_id",p.getName(),id,lot.get("id")));
 var teams=db.queryForList("SELECT t.id,t.name,t.manager_name,t.purse,t.reserved,count(tp.lot_id) AS squad_size,(u.email LIKE 'iplbot+%@auctionlive.internal') AS bot FROM auction_team t JOIN app_user u ON u.id=t.owner_id LEFT JOIN team_player tp ON tp.team_id=t.id WHERE t.room_id=? GROUP BY t.id,u.email ORDER BY t.name",id);
 var yourTeams=db.queryForList("SELECT t.id FROM auction_team t JOIN app_user u ON u.id=t.owner_id WHERE t.room_id=? AND u.email=?",UUID.class,id,p.getName());
 return Map.of("teams",teams,"yourTeams",yourTeams,"results",results,"bids",history,"room",room,"lots",lots,"role",roles.getFirst(),"version",room.get("version"),"serverTime",db.queryForObject("SELECT clock_timestamp()",(rs,n)->rs.getObject(1,java.time.OffsetDateTime.class)).toString());
 }
}
