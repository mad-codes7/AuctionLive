package com.auctionlive.auction;
import java.util.*;
import java.security.Principal;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;
@RestController
@RequestMapping("/api/v1/rooms/{roomId}/lots/{lotId}")
public class EnglishAuctionController {
 private final JdbcTemplate db;
 public EnglishAuctionController(JdbcTemplate db){this.db=db;}
 record Offer(@NotNull UUID requestId,@Min(1) @Max(1000000000000L) long amount){}
 private ResponseStatusException fail(HttpStatus s,String m){return new ResponseStatusException(s,m);}
 private Map<String,Object> one(String sql,Object... args){var rows=db.queryForList(sql,args);if(rows.isEmpty())throw fail(HttpStatus.NOT_FOUND,"Resource not found");return rows.getFirst();}
 private UUID user(Principal p){return (UUID)one("SELECT id FROM app_user WHERE email=? AND status='ACTIVE'",p.getName()).get("id");}
 private Map<String,Object> lockRoom(UUID room){var r=one("SELECT * FROM auction_room WHERE id=? FOR UPDATE",room);if(!"ENGLISH".equals(r.get("mode")))throw fail(HttpStatus.CONFLICT,"Mode not implemented");return r;}
 private Map<String,Object> lockLot(UUID room,UUID lot){return one("SELECT *, deadline <= clock_timestamp() AS expired FROM lot WHERE id=? AND room_id=? FOR UPDATE",lot,room);}
 private void owner(Map<String,Object> r,UUID u){if(!u.equals(r.get("owner_id")))throw fail(HttpStatus.FORBIDDEN,"Owner required");}
 private void event(UUID room,String type){long v=db.queryForObject("UPDATE auction_room SET version=version+1 WHERE id=? RETURNING version",Long.class,room);db.update("INSERT INTO outbox_event(id,room_id,room_version,event_type,payload) VALUES (?,?,?,?, '{}'::jsonb)",UUID.randomUUID(),room,v,type);}
 @PostMapping("/start") @Transactional public void start(Principal p,@PathVariable UUID roomId,@PathVariable UUID lotId){
 var r=lockRoom(roomId);owner(r,user(p));var l=lockLot(roomId,lotId);
 if(!Set.of("DRAFT","LOBBY","LIVE").contains(r.get("state"))||!"QUEUED".equals(l.get("status")))throw fail(HttpStatus.CONFLICT,"Cannot start lot");
 if(db.queryForObject("SELECT count(*) FROM lot WHERE room_id=? AND status='LIVE'",Long.class,roomId)>0)throw fail(HttpStatus.CONFLICT,"Another lot is live");
 db.update("UPDATE lot SET status='LIVE',deadline=clock_timestamp()+duration_seconds*interval '1 second',current_price=base_price WHERE id=?",lotId);
 db.update("UPDATE auction_room SET state='LIVE' WHERE id=?",roomId);event(roomId,"LOT_STARTED");
 }
 @PostMapping("/bids") @Transactional public Map<String,Object> bid(Principal p,@PathVariable UUID roomId,@PathVariable UUID lotId,@Valid @RequestBody Offer offer){
 var r=lockRoom(roomId);var l=lockLot(roomId,lotId);UUID u=user(p);
 if(db.queryForObject("SELECT count(*) FROM room_member WHERE room_id=? AND user_id=? AND role='BIDDER'",Long.class,roomId,u)==0)throw fail(HttpStatus.FORBIDDEN,"Bidder membership required");
 var w=one("SELECT * FROM wallet WHERE owner_id=? FOR UPDATE",u);UUID wallet=(UUID)w.get("id");
 var existing=db.queryForList("SELECT id,lot_id,amount,sequence FROM bid WHERE bidder_id=? AND request_id=?",u,offer.requestId());
 if(!existing.isEmpty()){var e=existing.getFirst();if(!lotId.equals(e.get("lot_id"))||offer.amount()!=((Number)e.get("amount")).longValue())throw fail(HttpStatus.CONFLICT,"Request ID reused");return e;}
 if(!"LIVE".equals(r.get("state"))||!"LIVE".equals(l.get("status"))||Boolean.TRUE.equals(l.get("expired")))throw fail(HttpStatus.CONFLICT,"Bidding closed");
 var prior=db.queryForList("SELECT bidder_id,amount FROM bid WHERE lot_id=? ORDER BY sequence DESC LIMIT 1",lotId);
 long minimum=prior.isEmpty()?((Number)l.get("base_price")).longValue():Math.addExact(((Number)prior.getFirst().get("amount")).longValue(),((Number)l.get("increment")).longValue());
 if(offer.amount()<minimum)throw fail(HttpStatus.BAD_REQUEST,"Bid below minimum");
 // Reserve every participant's latest bid until settlement; conservative interim policy.
 var holds=db.queryForList("SELECT amount FROM reservation WHERE lot_id=? AND wallet_id=?",lotId,wallet);
 long old=holds.isEmpty()?0:((Number)holds.getFirst().get("amount")).longValue();long delta=offer.amount()-old;
 if(((Number)w.get("balance")).longValue()-((Number)w.get("reserved")).longValue()<delta)throw fail(HttpStatus.CONFLICT,"Insufficient available credits");
 db.update("UPDATE wallet SET reserved=reserved+?,version=version+1 WHERE id=?",delta,wallet);
 db.update("INSERT INTO reservation(lot_id,wallet_id,amount) VALUES (?,?,?) ON CONFLICT(lot_id,wallet_id) DO UPDATE SET amount=excluded.amount",lotId,wallet,offer.amount());
 UUID id=UUID.randomUUID();var result=one("INSERT INTO bid(id,lot_id,bidder_id,amount,request_id) VALUES (?,?,?,?,?) RETURNING id,lot_id,amount,sequence",id,lotId,u,offer.amount(),offer.requestId());
 db.update("UPDATE lot SET current_price=? WHERE id=?",offer.amount(),lotId);event(roomId,"BID_ACCEPTED");return result;
 }
 @PostMapping("/settle") @Transactional public Map<String,Object> settle(Principal p,@PathVariable UUID roomId,@PathVariable UUID lotId){
 var r=lockRoom(roomId);owner(r,user(p));return settleExpired(roomId,lotId);
 }
 @Transactional public Map<String,Object> settleExpired(UUID roomId,UUID lotId){
 lockRoom(roomId);var l=lockLot(roomId,lotId);
 var previous=db.queryForList("SELECT * FROM settlement WHERE lot_id=?",lotId);if(!previous.isEmpty())return previous.getFirst();
 if(!"LIVE".equals(l.get("status"))||!Boolean.TRUE.equals(l.get("expired")))throw fail(HttpStatus.CONFLICT,"Deadline not reached");
 var bids=db.queryForList("SELECT bidder_id,amount FROM bid WHERE lot_id=? ORDER BY amount DESC,sequence ASC LIMIT 1",lotId);
 UUID winner=null;long price=0;if(!bids.isEmpty()&&((Number)bids.getFirst().get("amount")).longValue()>=((Number)l.get("reserve")).longValue()){winner=(UUID)bids.getFirst().get("bidder_id");price=((Number)bids.getFirst().get("amount")).longValue();}
 var holds=db.queryForList("SELECT w.id,w.owner_id,r.amount FROM reservation r JOIN wallet w ON w.id=r.wallet_id WHERE r.lot_id=? ORDER BY w.id FOR UPDATE OF w",lotId);
 for(var h:holds){UUID wid=(UUID)h.get("id");long held=((Number)h.get("amount")).longValue();long debit=Objects.equals(winner,h.get("owner_id"))?price:0;
 db.update("UPDATE wallet SET reserved=reserved-?,balance=balance-?,version=version+1 WHERE id=?",held,debit,wid);
 if(debit>0)db.update("INSERT INTO wallet_ledger(id,wallet_id,amount,type,reference_id) VALUES (?,?,?,?,?)",UUID.randomUUID(),wid,-debit,"AUCTION_PURCHASE",lotId);}
 db.update("DELETE FROM reservation WHERE lot_id=?",lotId);
 db.update("INSERT INTO settlement(lot_id,winner_id,amount) VALUES (?,?,?)",lotId,winner,price);
 db.update("UPDATE lot SET status=? WHERE id=?",winner==null?"UNSOLD":"SOLD",lotId);event(roomId,"LOT_SETTLED");
 return one("SELECT * FROM settlement WHERE lot_id=?",lotId);
 }
}
