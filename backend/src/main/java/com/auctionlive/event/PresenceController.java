package com.auctionlive.event;
import java.util.*;
import java.security.Principal;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;
@RestController
@RequestMapping("/api/v1/rooms/{room}/presence")
public class PresenceController {
 private final JdbcTemplate db;private final StringRedisTemplate redis;
 public PresenceController(JdbcTemplate db,StringRedisTemplate redis){this.db=db;this.redis=redis;}
 @GetMapping public Object presence(@PathVariable UUID room,Principal p){if(db.queryForObject("SELECT count(*) FROM room_member m JOIN app_user u ON u.id=m.user_id WHERE m.room_id=? AND u.email=? AND u.status='ACTIVE'",Long.class,room,p.getName())==0)throw new ResponseStatusException(HttpStatus.FORBIDDEN);String key="auctionlive:presence:"+room;redis.opsForZSet().removeRangeByScore(key,0,System.currentTimeMillis());Long count=redis.opsForZSet().zCard(key);return Map.of("online",count==null?0:count);}
}
