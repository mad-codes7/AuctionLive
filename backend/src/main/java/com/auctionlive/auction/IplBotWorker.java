package com.auctionlive.auction;
import java.util.*;import java.util.concurrent.ThreadLocalRandom;import org.springframework.jdbc.core.JdbcTemplate;import org.springframework.scheduling.annotation.Scheduled;import org.springframework.stereotype.Component;
@Component public class IplBotWorker{
 private final JdbcTemplate db;private final EnglishAuctionController engine;public IplBotWorker(JdbcTemplate db,EnglishAuctionController engine){this.db=db;this.engine=engine;}
 @Scheduled(fixedDelay=1800) public void bidForBotFranchises(){var rooms=db.queryForList("SELECT DISTINCT r.id FROM auction_room r JOIN lot l ON l.room_id=r.id JOIN auction_team t ON t.room_id=r.id JOIN app_user u ON u.id=t.owner_id WHERE r.mode='IPL' AND r.state='LIVE' AND l.status='LIVE' AND l.deadline>clock_timestamp() AND u.email LIKE 'iplbot+%@auctionlive.internal' ORDER BY r.id LIMIT 30",UUID.class);for(UUID room:rooms)try{bidOne(room);}catch(RuntimeException ignored){}}
 private void bidOne(UUID room){var rows=db.queryForList("""
 SELECT l.id lot_id,l.base_price,l.increment,t.id team_id,t.owner_id,u.email,t.purse,
 (SELECT count(*) FROM team_player tp WHERE tp.team_id=t.id) squad_size,
 (SELECT bidder_id FROM bid b WHERE b.lot_id=l.id ORDER BY sequence DESC LIMIT 1) leader,
 (SELECT amount FROM bid b WHERE b.lot_id=l.id ORDER BY sequence DESC LIMIT 1) last_amount,
 (SELECT count(*) FROM bid b WHERE b.lot_id=l.id AND b.bidder_id=t.owner_id) bot_bids
 FROM lot l JOIN auction_team t ON t.room_id=l.room_id JOIN app_user u ON u.id=t.owner_id JOIN auction_room r ON r.id=l.room_id
 WHERE l.room_id=? AND l.status='LIVE' AND l.deadline>clock_timestamp() AND r.mode='IPL' AND r.state='LIVE' AND u.email LIKE 'iplbot+%@auctionlive.internal' AND t.purse>=l.base_price ORDER BY md5(t.id::text || l.id::text)
 """,room);for(var row:rows){UUID bot=(UUID)row.get("owner_id");if(bot.equals(row.get("leader")))continue;if(((Number)row.get("squad_size")).intValue()>=25||((Number)row.get("bot_bids")).intValue()>=4)continue;long base=((Number)row.get("base_price")).longValue(),inc=((Number)row.get("increment")).longValue();long next=row.get("last_amount")==null?base:((Number)row.get("last_amount")).longValue()+inc;int multiplier=2+Math.floorMod(row.get("team_id").hashCode(),4);long cap=Math.min(((Number)row.get("purse")).longValue(),Math.multiplyExact(base,multiplier));if(next>cap||ThreadLocalRandom.current().nextInt(100)>62)continue;String email=(String)row.get("email");engine.bid(()->email,room,(UUID)row.get("lot_id"),new EnglishAuctionController.Offer(UUID.randomUUID(),next));return;}}
}