package com.auctionlive.room;
import java.util.*;
import java.security.Principal;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;
@RestController
@RequestMapping("/api/v1/rooms/{room}/lifecycle")
public class LifecycleController {
 private final JdbcTemplate db;
 public LifecycleController(JdbcTemplate db){this.db=db;}
 @PostMapping("/close") @Transactional public void close(Principal p,@PathVariable UUID room){
 var rows=db.queryForList("SELECT r.state FROM auction_room r JOIN app_user u ON u.id=r.owner_id WHERE r.id=? AND u.email=? AND u.status='ACTIVE' FOR UPDATE OF r",room,p.getName());
 if(rows.isEmpty())throw new ResponseStatusException(HttpStatus.FORBIDDEN);
 if(!Set.of("DRAFT","LOBBY","LIVE").contains(rows.getFirst().get("state")))throw new ResponseStatusException(HttpStatus.CONFLICT);
 if(db.queryForObject("SELECT count(*) FROM lot WHERE room_id=? AND status IN ('LIVE','QUEUED')",Long.class,room)>0)throw new ResponseStatusException(HttpStatus.CONFLICT,"Finish all lots first");
 if(db.queryForObject("SELECT count(*) FROM auction_team t JOIN auction_room r ON r.id=t.room_id WHERE t.room_id=? AND r.mode=\'IPL\' AND (SELECT count(*) FROM team_player WHERE team_id=t.id)<r.squad_min",Long.class,room)>0)throw new ResponseStatusException(HttpStatus.CONFLICT,"Minimum squad size not reached; re-auction unsold players or cancel");
 long version=db.queryForObject("UPDATE auction_room SET state='CLOSED',version=version+1 WHERE id=? RETURNING version",Long.class,room);
 db.update("INSERT INTO outbox_event(id,room_id,room_version,event_type,payload) VALUES (?,?,?,'ROOM_CLOSED','{}'::jsonb)",UUID.randomUUID(),room,version);
 }
 private Map<String,Object> owned(Principal p,UUID room){var rows=db.queryForList("SELECT r.state,r.mode FROM auction_room r JOIN app_user u ON u.id=r.owner_id WHERE r.id=? AND u.email=? AND u.status='ACTIVE' FOR UPDATE OF r",room,p.getName());if(rows.isEmpty())throw new ResponseStatusException(HttpStatus.FORBIDDEN);return rows.getFirst();}
 private void event(UUID room,String state){long v=db.queryForObject("UPDATE auction_room SET state=?,version=version+1 WHERE id=? RETURNING version",Long.class,state,room);db.update("INSERT INTO outbox_event(id,room_id,room_version,event_type,payload) VALUES (?,?,?,?, '{}'::jsonb)",UUID.randomUUID(),room,v,"ROOM_"+state);}
 @PostMapping("/pause") @Transactional public void pause(Principal p,@PathVariable UUID room){
 var r=owned(p,room);if(!"LIVE".equals(r.get("state"))||!Set.of("ENGLISH","SILENT","IPL","REVERSE").contains(r.get("mode")))throw new ResponseStatusException(HttpStatus.CONFLICT,"Pause unavailable");
 if(db.update("UPDATE lot SET paused_remaining_ms=ceil(extract(epoch FROM (deadline-clock_timestamp()))*1000)::bigint,deadline=NULL WHERE room_id=? AND status='LIVE' AND deadline>clock_timestamp()",room)!=1)throw new ResponseStatusException(HttpStatus.CONFLICT,"No active countdown");
 event(room,"PAUSED");
 }
 @PostMapping("/resume") @Transactional public void resume(Principal p,@PathVariable UUID room){
 if(!"PAUSED".equals(owned(p,room).get("state")))throw new ResponseStatusException(HttpStatus.CONFLICT);
 if(db.update("UPDATE lot SET deadline=clock_timestamp()+paused_remaining_ms*interval '1 millisecond',paused_remaining_ms=NULL WHERE room_id=? AND status='LIVE' AND paused_remaining_ms IS NOT NULL",room)!=1)throw new ResponseStatusException(HttpStatus.CONFLICT);
 event(room,"LIVE");
 }
 @PostMapping("/cancel") @Transactional public void cancel(Principal p,@PathVariable UUID room){
 if(!Set.of("DRAFT","SCHEDULED","LOBBY","LIVE","PAUSED").contains(owned(p,room).get("state")))throw new ResponseStatusException(HttpStatus.CONFLICT);
 var holds=db.queryForList("SELECT w.id,sum(r.amount) AS held FROM reservation r JOIN wallet w ON w.id=r.wallet_id JOIN lot l ON l.id=r.lot_id WHERE l.room_id=? GROUP BY w.id ORDER BY w.id",room);
 for(var h:holds)db.queryForList("SELECT id FROM wallet WHERE id=? FOR UPDATE",h.get("id"));
 for(var h:holds)db.update("UPDATE wallet SET reserved=reserved-?,version=version+1 WHERE id=?",h.get("held"),h.get("id"));
 db.update("DELETE FROM reservation WHERE lot_id IN (SELECT id FROM lot WHERE room_id=?)",room);
 db.update("UPDATE auction_team SET reserved=0 WHERE room_id=?",room);
 db.update("UPDATE lot SET status='CANCELLED',deadline=NULL,paused_remaining_ms=NULL WHERE room_id=? AND status IN ('LIVE','QUEUED')",room);
 event(room,"CANCELLED");
 }
}
