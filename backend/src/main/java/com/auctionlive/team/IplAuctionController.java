package com.auctionlive.team;
import java.security.Principal;
import java.util.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/v1/rooms/{room}/ipl")
public class IplAuctionController {
 private static final int MAX_AUCTION_PLAYERS = 300; // Bounded, with room for the 282-player 2027 pool.
 private static final List<String> FRANCHISES=List.of("Chennai Super Kings","Mumbai Indians","Royal Challengers Bengaluru","Kolkata Knight Riders","Rajasthan Royals","Sunrisers Hyderabad","Delhi Capitals","Punjab Kings");
 private final JdbcTemplate db; private final PasswordEncoder encoder;
 public IplAuctionController(JdbcTemplate db,PasswordEncoder encoder){this.db=db;this.encoder=encoder;}
 private UUID user(Principal p){return db.queryForObject("SELECT id FROM app_user WHERE email=? AND status='ACTIVE'",UUID.class,p.getName());}
 private void member(UUID room,Principal p){if(db.queryForObject("SELECT count(*) FROM room_member m JOIN app_user u ON u.id=m.user_id WHERE m.room_id=? AND u.email=? AND u.status='ACTIVE'",Long.class,room,p.getName())==0)throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Join this auction first");}
 private void ownerDraft(UUID room,Principal p){if(db.queryForList("SELECT r.id FROM auction_room r JOIN app_user u ON u.id=r.owner_id WHERE r.id=? AND u.email=? AND u.status='ACTIVE' AND r.mode='IPL' AND r.state='DRAFT' FOR UPDATE OF r",room,p.getName()).isEmpty())throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Only the host can configure a draft IPL auction");}
 record Settings(@Min(1000) @Max(1000000) long teamPurse,@Min(10) @Max(3600) int durationSeconds){}
 @GetMapping("/settings") public Map<String,Object> settings(@PathVariable UUID room,Principal p){member(room,p);var rows=db.queryForList("SELECT default_team_purse,default_lot_duration_seconds,squad_min,squad_max FROM auction_room WHERE id=? AND mode='IPL'",room);if(rows.isEmpty())throw new ResponseStatusException(HttpStatus.NOT_FOUND);var r=rows.getFirst();return Map.of("teamPurse",r.get("default_team_purse"),"durationSeconds",r.get("default_lot_duration_seconds"),"squadMin",r.get("squad_min"),"squadMax",r.get("squad_max"));}
 @PostMapping("/settings") @Transactional public void saveSettings(@PathVariable UUID room,Principal p,@Valid @RequestBody Settings s){ownerDraft(room,p);if(db.queryForObject("SELECT count(*) FROM auction_team WHERE room_id=?",Long.class,room)>0||db.queryForObject("SELECT count(*) FROM lot WHERE room_id=?",Long.class,room)>0)throw new ResponseStatusException(HttpStatus.CONFLICT,"Settings are locked after franchises or players are created");db.update("UPDATE auction_room SET default_team_purse=?,default_lot_duration_seconds=? WHERE id=?",s.teamPurse(),s.durationSeconds(),room);}
 record Manager(@NotNull UUID userId,@NotBlank @Size(max=80) String managerName,@NotBlank String franchise){}
 record PlayerSeed(@NotBlank @Size(max=160) String name,@NotBlank @Size(max=80) String nationality,@NotBlank @Size(max=60) String category,@NotBlank @Size(max=60) String setKey,boolean capped,@Min(1) @Max(1000000000) long basePrice,@Min(1) @Max(1000000000) long increment,@NotNull @Size(max=4000) String description,@NotNull @Size(max=2000) String stats,@Size(max=1000) String imageUrl){}
 record Launch(@Min(1000) @Max(1000000) long teamPurse,@Min(10) @Max(3600) int durationSeconds,@Size(min=1,max=8) List<@Valid Manager> assignments,@Size(min=1,max=MAX_AUCTION_PLAYERS) List<@Valid PlayerSeed> players){}
 private List<Map<String,Object>> createTeams(UUID room,List<Manager> managers,long purse){
  Set<UUID> users=new HashSet<>();Set<String> names=new HashSet<>();
  for(Manager m:managers){if(!FRANCHISES.contains(m.franchise())||!users.add(m.userId())||!names.add(m.franchise()))throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Choose a unique manager and franchise for every human team");if(db.queryForObject("SELECT count(*) FROM room_member WHERE room_id=? AND user_id=? AND role IN ('OWNER','BIDDER')",Long.class,room,m.userId())==0)throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Every human manager must join the room as a bidder first");}
  List<Map<String,Object>> out=new ArrayList<>();
  for(String franchise:FRANCHISES){Manager selected=managers.stream().filter(m->m.franchise().equals(franchise)).findFirst().orElse(null);UUID ownerId;boolean bot=selected==null;String managerName;
   if(!bot){ownerId=selected.userId();managerName=selected.managerName().trim();}
   else{String slug=franchise.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+","-").replaceAll("(^-|-$)","");String email="iplbot+"+slug+"@auctionlive.internal";UUID candidate=UUID.randomUUID();db.update("INSERT INTO app_user(id,email,password_hash,status) VALUES (?,?,?,'ACTIVE') ON CONFLICT(email) DO UPDATE SET status='ACTIVE'",candidate,email,encoder.encode(UUID.randomUUID().toString()));ownerId=db.queryForObject("SELECT id FROM app_user WHERE email=?",UUID.class,email);managerName="AI Manager";db.update("INSERT INTO user_role(user_id,role) VALUES (?,'BIDDER') ON CONFLICT DO NOTHING",ownerId);db.update("INSERT INTO wallet(id,owner_id,balance,reserved) VALUES (?,?,0,0) ON CONFLICT(owner_id) DO NOTHING",UUID.randomUUID(),ownerId);db.update("INSERT INTO room_member(room_id,user_id,role) VALUES (?,?,'BIDDER') ON CONFLICT(room_id,user_id) DO UPDATE SET role='BIDDER'",room,ownerId);}
   UUID teamId=UUID.randomUUID();db.update("INSERT INTO auction_team(id,room_id,owner_id,name,purse,manager_name) VALUES (?,?,?,?,?,?)",teamId,room,ownerId,franchise,purse,managerName);out.add(Map.of("id",teamId,"name",franchise,"managerName",managerName,"bot",bot));
  }return out;
 }
 private int createPlayers(UUID room,List<PlayerSeed> players,int duration){
  Set<String> names=new HashSet<>();int position=0;
  for(PlayerSeed p:players){if(!names.add(p.name().trim().toLowerCase(Locale.ROOT)))throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Player names must be unique");if(p.basePrice()<1||p.increment()<1)throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Invalid player base price or bid increment");UUID lot=UUID.randomUUID();
   db.update("INSERT INTO lot(id,room_id,title,description,base_price,reserve,increment,quantity,duration_seconds,queue_position) VALUES (?,?,?,?,?,?,?,1,?,?)",lot,room,p.name().trim(),p.description(),p.basePrice(),p.basePrice(),p.increment(),duration,position++);
   db.update("INSERT INTO auction_player(lot_id,category,set_key,nationality,is_capped,player_image_url,stats) VALUES (?,?,?,?,?,?,jsonb_build_object('summary',?::text))",lot,p.category(),p.setKey(),p.nationality(),p.capped(),p.imageUrl()==null?"":p.imageUrl(),p.stats());
  }return position;
 }
 @PostMapping("/launch") @Transactional public Map<String,Object> launch(@PathVariable UUID room,Principal p,@Valid @RequestBody Launch input){
  ownerDraft(room,p);if(db.queryForObject("SELECT count(*) FROM auction_team WHERE room_id=?",Long.class,room)>0||db.queryForObject("SELECT count(*) FROM lot WHERE room_id=?",Long.class,room)>0)throw new ResponseStatusException(HttpStatus.CONFLICT,"This room is already configured");
  if(input.assignments()==null||input.assignments().isEmpty()||input.players()==null||input.players().isEmpty())throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Choose at least one manager and one player set");
  db.update("UPDATE auction_room SET default_team_purse=?,default_lot_duration_seconds=? WHERE id=?",input.teamPurse(),input.durationSeconds(),room);
  var teams=createTeams(room,input.assignments(),input.teamPurse());int count=createPlayers(room,input.players(),input.durationSeconds());
  return Map.of("teams",teams,"teamCount",8,"humanTeams",input.assignments().size(),"botTeams",8-input.assignments().size(),"playerCount",count);
 }
 record PlayerImport(@Size(min=1,max=MAX_AUCTION_PLAYERS) List<@Valid PlayerSeed> players){}
 @PostMapping("/players/import") @Transactional public Map<String,Object> importPlayers(@PathVariable UUID room,Principal p,@Valid @RequestBody PlayerImport input){
  ownerDraft(room,p);if(db.queryForObject("SELECT count(*) FROM auction_team WHERE room_id=?",Long.class,room)!=8)throw new ResponseStatusException(HttpStatus.CONFLICT,"Configure all eight franchises first");if(db.queryForObject("SELECT count(*) FROM lot WHERE room_id=?",Long.class,room)>0)throw new ResponseStatusException(HttpStatus.CONFLICT,"Player pool already exists");int duration=db.queryForObject("SELECT default_lot_duration_seconds FROM auction_room WHERE id=?",Integer.class,room);return Map.of("imported",createPlayers(room,input.players(),duration));
 }
 @GetMapping("/players") public List<Map<String,Object>> players(@PathVariable UUID room,Principal p){member(room,p);return db.queryForList("SELECT l.id,l.title AS name,l.description,l.status,l.base_price,l.current_price,l.increment,l.deadline,ap.category,ap.set_key,ap.nationality,ap.is_capped,ap.player_image_url,ap.stats->>'summary' AS stats,(SELECT t.name FROM team_player tp JOIN auction_team t ON t.id=tp.team_id WHERE tp.lot_id=l.id) AS team,(SELECT tp.price FROM team_player tp WHERE tp.lot_id=l.id) AS sold_price FROM lot l JOIN auction_player ap ON ap.lot_id=l.id WHERE l.room_id=? ORDER BY l.queue_position,l.created_at,l.id",room);}
}
