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
 long version=db.queryForObject("UPDATE auction_room SET state='CLOSED',version=version+1 WHERE id=? RETURNING version",Long.class,room);
 db.update("INSERT INTO outbox_event(id,room_id,room_version,event_type,payload) VALUES (?,?,?,'ROOM_CLOSED','{}'::jsonb)",UUID.randomUUID(),room,version);
 }
}
