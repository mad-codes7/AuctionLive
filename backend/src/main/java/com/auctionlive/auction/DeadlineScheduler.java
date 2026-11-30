package com.auctionlive.auction;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
@Component
public class DeadlineScheduler {
 private static final Logger log=LoggerFactory.getLogger(DeadlineScheduler.class);
 private final JdbcTemplate db;private final EnglishAuctionController engine;
 public DeadlineScheduler(JdbcTemplate db,EnglishAuctionController engine){this.db=db;this.engine=engine;}
 @Scheduled(fixedDelay=1000) public void settleDue(){
 var due=db.queryForList("SELECT l.id,l.room_id FROM lot l JOIN auction_room r ON r.id=l.room_id WHERE l.status='LIVE' AND l.deadline<=clock_timestamp() AND r.mode IN ('ENGLISH','SILENT','SEALED','VICKREY','MULTI_UNIT','DUTCH','REVERSE','IPL') ORDER BY l.deadline LIMIT 100");
 for(var row:due){try{engine.settleExpired((UUID)row.get("room_id"),(UUID)row.get("id"));}catch(RuntimeException e){log.warn("Settlement retry required for lot {}",row.get("id"),e);}}
 }
}
