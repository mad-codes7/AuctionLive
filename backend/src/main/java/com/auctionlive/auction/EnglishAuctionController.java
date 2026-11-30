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
 private Map<String,Object> lockRoom(UUID room){var r=one("SELECT * FROM auction_room WHERE id=? FOR UPDATE",room);if(!Set.of("ENGLISH","SILENT","SEALED","VICKREY","MULTI_UNIT","DUTCH","REVERSE","IPL").contains(r.get("mode")))throw fail(HttpStatus.CONFLICT,"Mode not implemented");return r;}
 private Map<String,Object> lockLot(UUID room,UUID lot){return one("SELECT *, deadline <= clock_timestamp() AS expired FROM lot WHERE id=? AND room_id=? FOR UPDATE",lot,room);}
 private void owner(Map<String,Object> r,UUID u){if(!u.equals(r.get("owner_id")))throw fail(HttpStatus.FORBIDDEN,"Owner required");}
 private void event(UUID room,String type){long v=db.queryForObject("UPDATE auction_room SET version=version+1 WHERE id=? RETURNING version",Long.class,room);db.update("INSERT INTO outbox_event(id,room_id,room_version,event_type,payload) VALUES (?,?,?,?, '{}'::jsonb)",UUID.randomUUID(),room,v,type);}
 @PostMapping("/start") @Transactional public void start(Principal p,@PathVariable UUID roomId,@PathVariable UUID lotId){
 var r=lockRoom(roomId);owner(r,user(p));var l=lockLot(roomId,lotId);
 if(!Set.of("DRAFT","LOBBY","LIVE").contains(r.get("state"))||!"QUEUED".equals(l.get("status")))throw fail(HttpStatus.CONFLICT,"Cannot start lot");
 if("DUTCH".equals(r.get("mode"))&&(((Number)l.get("reserve")).longValue()<1||((Number)l.get("reserve")).longValue()>((Number)l.get("base_price")).longValue()))throw fail(HttpStatus.BAD_REQUEST,"Dutch floor must be positive and no higher than base");
 if("IPL".equals(r.get("mode"))&&(db.queryForObject("SELECT count(*) FROM auction_player WHERE lot_id=?",Long.class,lotId)==0||db.queryForObject("SELECT count(*) FROM auction_team WHERE room_id=?",Long.class,roomId)==0))throw fail(HttpStatus.CONFLICT,"Register player and teams first");
 if(db.queryForObject("SELECT count(*) FROM lot WHERE room_id=? AND status='LIVE'",Long.class,roomId)>0)throw fail(HttpStatus.CONFLICT,"Another lot is live");
 db.update("UPDATE lot SET status='LIVE',deadline=clock_timestamp()+CASE WHEN source_lot_id IS NOT NULL AND (SELECT accelerated_seconds FROM auction_room WHERE id=lot.room_id)>0 THEN (SELECT accelerated_seconds FROM auction_room WHERE id=lot.room_id) ELSE duration_seconds END*interval '1 second',current_price=base_price,started_at=clock_timestamp() WHERE id=?",lotId);
 db.update("UPDATE auction_room SET state='LIVE' WHERE id=?",roomId);event(roomId,"LOT_STARTED");
 }
 @PostMapping("/bids") @Transactional public Map<String,Object> bid(Principal p,@PathVariable UUID roomId,@PathVariable UUID lotId,@Valid @RequestBody Offer offer){
 var r=lockRoom(roomId);var l=lockLot(roomId,lotId);UUID u=user(p);
 boolean ipl="IPL".equals(r.get("mode"));
 if(db.queryForObject("SELECT count(*) FROM room_member m JOIN auction_room ar ON ar.id=m.room_id WHERE m.room_id=? AND m.user_id=? AND (m.role='BIDDER' OR (m.role='OWNER' AND ar.mode='IPL'))",Long.class,roomId,u)==0)throw fail(HttpStatus.FORBIDDEN,"Bidder membership required");
 boolean reverse="REVERSE".equals(r.get("mode"));boolean dutch="DUTCH".equals(r.get("mode"));
 boolean ascending=Set.of("ENGLISH","SILENT").contains(r.get("mode"));
 if(ascending)db.queryForList("SELECT id FROM wallet WHERE owner_id=? OR id IN (SELECT wallet_id FROM reservation WHERE lot_id=?) ORDER BY id FOR UPDATE",u,lotId);
 var w=one("SELECT * FROM wallet WHERE owner_id=? FOR UPDATE",u);UUID wallet=(UUID)w.get("id");
 var existing=db.queryForList("SELECT id,lot_id,amount,sequence FROM bid WHERE bidder_id=? AND request_id=?",u,offer.requestId());
 if(!existing.isEmpty()){var e=existing.getFirst();if(!lotId.equals(e.get("lot_id"))||offer.amount()!=((Number)e.get("amount")).longValue())throw fail(HttpStatus.CONFLICT,"Request ID reused");return e;}
 if(!"LIVE".equals(r.get("state"))||!"LIVE".equals(l.get("status"))||Boolean.TRUE.equals(l.get("expired")))throw fail(HttpStatus.CONFLICT,"Bidding closed");
 var prior=db.queryForList("SELECT bidder_id,amount FROM bid WHERE lot_id=? ORDER BY sequence DESC LIMIT 1",lotId);
 boolean sealed=Set.of("SEALED","VICKREY","MULTI_UNIT").contains(r.get("mode"));
 long minimum=sealed||prior.isEmpty()?((Number)l.get("base_price")).longValue():Math.addExact(((Number)prior.getFirst().get("amount")).longValue(),((Number)l.get("increment")).longValue());
 if(reverse){if(db.queryForObject("SELECT count(*) FROM supplier_qualification WHERE room_id=? AND user_id=?",Long.class,roomId,u)==0)throw fail(HttpStatus.FORBIDDEN,"Supplier not qualified");long max=prior.isEmpty()?((Number)l.get("base_price")).longValue():((Number)prior.getFirst().get("amount")).longValue()-((Number)l.get("increment")).longValue();if(offer.amount()>max)throw fail(HttpStatus.BAD_REQUEST,"Offer above maximum");}
 else if(dutch){long ask=db.queryForObject("SELECT greatest(reserve,base_price-increment*floor(extract(epoch from (clock_timestamp()-started_at))/5)::bigint) FROM lot WHERE id=?",Long.class,lotId);if(offer.amount()!=ask)throw fail(HttpStatus.CONFLICT,"Price changed; refresh and accept again");}
 else if(offer.amount()<minimum)throw fail(HttpStatus.BAD_REQUEST,"Bid below minimum");
 // Reserve every participant's latest bid until settlement; conservative interim policy.
 if(Boolean.TRUE.equals(db.queryForObject("SELECT deadline<=clock_timestamp() FROM lot WHERE id=?",Boolean.class,lotId)))throw fail(HttpStatus.CONFLICT,"Bidding closed");
 if(ipl){var team=one("SELECT * FROM auction_team WHERE room_id=? AND owner_id=? FOR UPDATE",roomId,u);UUID tid=(UUID)team.get("id");
 if(db.queryForObject("SELECT count(*) FROM team_player WHERE team_id=?",Long.class,tid)>=((Number)r.get("squad_max")).intValue())throw fail(HttpStatus.CONFLICT,"Squad full");
 var category=one("SELECT category FROM auction_player WHERE lot_id=?",lotId).get("category");
 var limits=db.queryForList("SELECT max_players FROM squad_category_limit WHERE room_id=? AND category=?",roomId,category);
 if(!limits.isEmpty()&&db.queryForObject("SELECT count(*) FROM team_player tp JOIN auction_player ap ON ap.lot_id=tp.lot_id WHERE tp.team_id=? AND ap.category=?",Long.class,tid,category)>=((Number)limits.getFirst().get("max_players")).intValue())throw fail(HttpStatus.CONFLICT,"Category limit reached");
 long need=Math.max(0,((Number)r.get("squad_min")).longValue()-db.queryForObject("SELECT count(*) FROM team_player WHERE team_id=?",Long.class,tid)-1);long cheapest=db.queryForObject("SELECT coalesce(min(base_price),0) FROM lot WHERE room_id=? AND status='QUEUED'",Long.class,roomId);if(need>0&&(cheapest==0||offer.amount()+need*cheapest>((Number)team.get("purse")).longValue()))throw fail(HttpStatus.CONFLICT,"Preserve purse for minimum squad");
 if(offer.amount()>((Number)team.get("purse")).longValue())throw fail(HttpStatus.CONFLICT,"Insufficient team purse");
 db.update("UPDATE auction_team SET reserved=CASE WHEN id=? THEN ? ELSE 0 END WHERE room_id=?",tid,offer.amount(),roomId);
 }else if(!reverse){var holds=db.queryForList("SELECT amount FROM reservation WHERE lot_id=? AND wallet_id=?",lotId,wallet);
 long old=holds.isEmpty()?0:((Number)holds.getFirst().get("amount")).longValue();long delta=offer.amount()-old;
 if(((Number)w.get("balance")).longValue()-((Number)w.get("reserved")).longValue()<delta)throw fail(HttpStatus.CONFLICT,"Insufficient available credits");
 db.update("UPDATE wallet SET reserved=reserved+?,version=version+1 WHERE id=?",delta,wallet);
 db.update("INSERT INTO reservation(lot_id,wallet_id,amount) VALUES (?,?,?) ON CONFLICT(lot_id,wallet_id) DO UPDATE SET amount=excluded.amount",lotId,wallet,offer.amount());
 if(ascending){var others=db.queryForList("SELECT wallet_id,amount FROM reservation WHERE lot_id=? AND wallet_id<>?",lotId,wallet);for(var h:others)db.update("UPDATE wallet SET reserved=reserved-?,version=version+1 WHERE id=?",h.get("amount"),h.get("wallet_id"));db.update("DELETE FROM reservation WHERE lot_id=? AND wallet_id<>?",lotId,wallet);}
 }
 UUID id=UUID.randomUUID();var result=one("INSERT INTO bid(id,lot_id,bidder_id,amount,request_id) VALUES (?,?,?,?,?) RETURNING id,lot_id,amount,sequence",id,lotId,u,offer.amount(),offer.requestId());
 if(!sealed){db.update("UPDATE lot SET current_price=? WHERE id=?",offer.amount(),lotId);
 if(ascending||ipl){db.update("UPDATE lot SET deadline=deadline+?*interval '1 second',extensions_used=extensions_used+1 WHERE id=? AND extensions_used<? AND deadline-clock_timestamp()<=?*interval '1 second'",r.get("extension_seconds"),lotId,r.get("extension_limit"),r.get("sniping_window"));
 if(!prior.isEmpty()&&!u.equals(prior.getFirst().get("bidder_id")))db.update("INSERT INTO auction_notification(id,user_id,room_id,lot_id,kind) VALUES (?,?,?,?,?)",UUID.randomUUID(),prior.getFirst().get("bidder_id"),roomId,lotId,"OUTBID");}
 event(roomId,"BID_ACCEPTED");}if(dutch){db.update("UPDATE lot SET deadline=clock_timestamp() WHERE id=?",lotId);settleExpired(roomId,lotId);}return result;
 }
 @PostMapping("/settle") @Transactional public Map<String,Object> settle(Principal p,@PathVariable UUID roomId,@PathVariable UUID lotId){
 var r=lockRoom(roomId);owner(r,user(p));return settleExpired(roomId,lotId);
 }
 @Transactional public Map<String,Object> settleExpired(UUID roomId,UUID lotId){
 var r=lockRoom(roomId);var l=lockLot(roomId,lotId);
 var previous=db.queryForList("SELECT * FROM settlement WHERE lot_id=?",lotId);if(!previous.isEmpty())return previous.getFirst();
 if(!"LIVE".equals(l.get("status"))||!Boolean.TRUE.equals(l.get("expired")))throw fail(HttpStatus.CONFLICT,"Deadline not reached");
 var bids=db.query("SELECT bidder_id,amount,sequence FROM bid WHERE lot_id=?",(rs,i)->new AuctionRules.Offer(rs.getObject("bidder_id",UUID.class),rs.getLong("amount"),rs.getLong("sequence")),lotId);
 var winners=AuctionRules.determine(AuctionRules.Mode.valueOf(r.get("mode").toString()),bids,((Number)l.get("reserve")).longValue(),"IPL".equals(r.get("mode"))?1:((Number)l.get("quantity")).intValue());
 var prices=new HashMap<UUID,Long>();for(var w:winners)prices.put(w.bidder(),w.price());
 UUID winner=winners.size()==1?winners.getFirst().bidder():null;long price=winners.stream().mapToLong(AuctionRules.Winner::price).sum();
 var holds=db.queryForList("SELECT w.id,w.owner_id,r.amount FROM reservation r JOIN wallet w ON w.id=r.wallet_id WHERE r.lot_id=? ORDER BY w.id FOR UPDATE OF w",lotId);
 for(var h:holds){UUID wid=(UUID)h.get("id");long held=((Number)h.get("amount")).longValue();long debit=prices.getOrDefault((UUID)h.get("owner_id"),0L);
 db.update("UPDATE wallet SET reserved=reserved-?,balance=balance-?,version=version+1 WHERE id=?",held,debit,wid);
 if(debit>0)db.update("INSERT INTO wallet_ledger(id,wallet_id,amount,type,reference_id) VALUES (?,?,?,?,?)",UUID.randomUUID(),wid,-debit,"AUCTION_PURCHASE",lotId);}
 db.update("DELETE FROM reservation WHERE lot_id=?",lotId);
 if("IPL".equals(r.get("mode"))){for(var win:winners){var team=one("SELECT id FROM auction_team WHERE room_id=? AND owner_id=? FOR UPDATE",roomId,win.bidder());db.update("UPDATE auction_team SET purse=purse-?,reserved=0 WHERE id=?",win.price(),team.get("id"));db.update("INSERT INTO team_player(team_id,lot_id,price) VALUES (?,?,?)",team.get("id"),lotId,win.price());}db.update("UPDATE auction_team SET reserved=0 WHERE room_id=?",roomId);}
 db.update("INSERT INTO settlement(lot_id,winner_id,amount) VALUES (?,?,?)",lotId,winner,price);
 for(var w:winners){db.update("INSERT INTO settlement_winner(lot_id,user_id,price) VALUES (?,?,?)",lotId,w.bidder(),w.price());db.update("INSERT INTO auction_notification(id,user_id,room_id,lot_id,kind) VALUES (?,?,?,?,?)",UUID.randomUUID(),w.bidder(),roomId,lotId,"WINNER");}
 db.update("UPDATE lot SET status=? WHERE id=?",winners.isEmpty()?"UNSOLD":"SOLD",lotId);event(roomId,"LOT_SETTLED");
 return one("SELECT * FROM settlement WHERE lot_id=?",lotId);
 }
}
