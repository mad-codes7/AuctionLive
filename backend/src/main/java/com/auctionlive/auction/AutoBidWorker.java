package com.auctionlive.auction;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
@Component
public class AutoBidWorker {
 private static final Logger log=LoggerFactory.getLogger(AutoBidWorker.class);
 private final JdbcTemplate db;private final EnglishAuctionController engine;private final TransactionTemplate tx;
 public AutoBidWorker(JdbcTemplate db,EnglishAuctionController engine,TransactionTemplate tx){this.db=db;this.engine=engine;this.tx=tx;}
 @Scheduled(fixedDelay=500) public void run(){
 var rooms=db.queryForList("SELECT DISTINCT r.id FROM auction_room r JOIN lot l ON l.room_id=r.id JOIN auto_bid a ON a.lot_id=l.id WHERE r.state='LIVE' AND r.mode IN ('ENGLISH','SILENT') AND l.status='LIVE' AND l.deadline>clock_timestamp() ORDER BY r.id LIMIT 100",UUID.class);
 for(UUID room:rooms){try{tx.executeWithoutResult(status->step(room));}catch(RuntimeException e){log.debug("Auto-bid retry for room {}",room,e);}}
 }
 private void step(UUID room){
 if(db.queryForList("SELECT id FROM auction_room WHERE id=? AND state='LIVE' FOR UPDATE SKIP LOCKED",room).isEmpty())return;
 var lots=db.queryForList("SELECT id,base_price,increment FROM lot WHERE room_id=? AND status='LIVE' AND deadline>clock_timestamp()",room);if(lots.isEmpty())return;
 var l=lots.getFirst();UUID lot=(UUID)l.get("id");var prior=db.queryForList("SELECT bidder_id,amount FROM bid WHERE lot_id=? ORDER BY sequence DESC LIMIT 1",lot);
 UUID leader=prior.isEmpty()?null:(UUID)prior.getFirst().get("bidder_id");long amount=prior.isEmpty()?((Number)l.get("base_price")).longValue():Math.addExact(((Number)prior.getFirst().get("amount")).longValue(),((Number)l.get("increment")).longValue());
 if(amount>1000000000000L)return;
 var candidates=db.queryForList("SELECT a.user_id,u.email FROM auto_bid a JOIN app_user u ON u.id=a.user_id JOIN room_member m ON m.user_id=u.id AND m.room_id=? JOIN wallet w ON w.owner_id=u.id WHERE a.lot_id=? AND a.max_amount>=? AND u.status='ACTIVE' AND m.role='BIDDER' AND w.balance-w.reserved>=? ORDER BY a.max_amount DESC,a.created_at,a.user_id",room,lot,amount,amount);
 for(var c:candidates){if(Objects.equals(leader,c.get("user_id")))continue;String email=(String)c.get("email");engine.bid(()->email,room,lot,new EnglishAuctionController.Offer(UUID.randomUUID(),amount));return;}
 }
}
