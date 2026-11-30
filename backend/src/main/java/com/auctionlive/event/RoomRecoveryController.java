package com.auctionlive.event;
import java.util.*;
import java.security.Principal;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;
@RestController
@RequestMapping("/api/v1/rooms/{room}")
public class RoomRecoveryController {
 private final JdbcTemplate db;
 public RoomRecoveryController(JdbcTemplate db){this.db=db;}
 @GetMapping("/events") public Object events(@PathVariable UUID room,Principal p,@RequestParam(defaultValue="0") long after){if(db.queryForObject("SELECT count(*) FROM room_member m JOIN app_user u ON u.id=m.user_id WHERE m.room_id=? AND u.email=? AND u.status='ACTIVE'",Long.class,room,p.getName())==0)throw new ResponseStatusException(HttpStatus.FORBIDDEN);return db.queryForList("SELECT room_version,event_type,created_at FROM outbox_event WHERE room_id=? AND room_version>? ORDER BY room_version LIMIT 200",room,after);}
}
