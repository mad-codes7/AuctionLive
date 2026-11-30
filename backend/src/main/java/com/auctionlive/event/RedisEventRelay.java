package com.auctionlive.event;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.transaction.annotation.Transactional;
@Component
public class RedisEventRelay {
 private final JdbcTemplate db;private final StringRedisTemplate redis;
 public RedisEventRelay(JdbcTemplate db,StringRedisTemplate redis){this.db=db;this.redis=redis;}
 @Scheduled(fixedDelay=250) @Transactional public void publish(){
 var events=db.queryForList("SELECT id,room_id,room_version FROM outbox_event WHERE published_at IS NULL ORDER BY created_at LIMIT 100 FOR UPDATE SKIP LOCKED");
 for(var e:events){redis.opsForStream().add("auctionlive:events",java.util.Map.of("room",e.get("room_id").toString(),"version",e.get("room_version").toString(),"eventId",e.get("id").toString()));redis.opsForStream().trim("auctionlive:events",10000,true);redis.convertAndSend("auctionlive:room-events",e.get("room_id")+":"+e.get("room_version"));db.update("UPDATE outbox_event SET published_at=clock_timestamp() WHERE id=?",e.get("id"));}
 }
}
