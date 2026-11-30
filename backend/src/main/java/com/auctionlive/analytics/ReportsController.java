package com.auctionlive.analytics;
import java.util.*;
import java.security.Principal;
import java.nio.charset.StandardCharsets;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
@RestController
@RequestMapping("/api/v1/rooms/{room}/reports")
public class ReportsController {
 private final JdbcTemplate db;
 public ReportsController(JdbcTemplate db){this.db=db;}
 private void member(Principal p,UUID room){if(db.queryForObject("SELECT count(*) FROM room_member m JOIN app_user u ON u.id=m.user_id WHERE m.room_id=? AND u.email=? AND u.status='ACTIVE'",Long.class,room,p.getName())==0)throw new ResponseStatusException(HttpStatus.FORBIDDEN);}
 @GetMapping("/summary") public Object summary(Principal p,@PathVariable UUID room){
 member(p,room);
 return db.queryForMap("SELECT count(*) AS lots,count(*) FILTER(WHERE l.status='SOLD') AS sold,count(*) FILTER(WHERE l.status='UNSOLD') AS unsold,coalesce(sum(s.amount),0) AS total_credits FROM lot l LEFT JOIN settlement s ON s.lot_id=l.id WHERE l.room_id=?",room);
 }
 @GetMapping("/results") public Object results(Principal p,@PathVariable UUID room){member(p,room);return rows(room);}
 private List<Map<String,Object>> rows(UUID room){return db.queryForList("SELECT l.id,l.title,l.status,s.amount, s.created_at AS settled_at FROM lot l JOIN settlement s ON s.lot_id=l.id WHERE l.room_id=? ORDER BY s.created_at,l.id",room);}
 @GetMapping("/replay") public Object replay(Principal p,@PathVariable UUID room,@RequestParam(defaultValue="0") long after){
 member(p,room);
 return db.queryForList("SELECT b.sequence,l.title,b.amount,b.created_at FROM bid b JOIN lot l ON l.id=b.lot_id JOIN auction_room r ON r.id=l.room_id WHERE l.room_id=? AND l.status IN ('SOLD','UNSOLD') AND r.mode NOT IN ('SEALED','VICKREY','MULTI_UNIT') AND b.sequence>? ORDER BY b.sequence LIMIT 500",room,after);
 }
 private String cell(Object value){String s=Objects.toString(value,"");if(!s.isEmpty()&&"=+-@\t\r\n".indexOf(s.stripLeading().isEmpty()?s.charAt(0):s.stripLeading().charAt(0))>=0)s="'"+s;return "\""+s.replace("\"","\"\"")+"\"";}
 @GetMapping(value="/results.csv",produces="text/csv") public ResponseEntity<byte[]> csv(Principal p,@PathVariable UUID room){
 member(p,room);var out=new StringBuilder("lot,title,status,credits,settled_at\r\n");
 for(var r:rows(room)){out.append(String.join(",",List.of(cell(r.get("id")),cell(r.get("title")),cell(r.get("status")),cell(r.get("amount")),cell(r.get("settled_at"))))).append("\r\n");}
 return ResponseEntity.ok().header(HttpHeaders.CONTENT_DISPOSITION,"attachment; filename=auction-results.csv").contentType(new MediaType("text","csv",StandardCharsets.UTF_8)).body(out.toString().getBytes(StandardCharsets.UTF_8));
 }
 @GetMapping(value="/results.pdf",produces="application/pdf") public ResponseEntity<byte[]> pdf(Principal p,@PathVariable UUID room) throws java.io.IOException {
 member(p,room);
 try(var document=new org.apache.pdfbox.pdmodel.PDDocument();var bytes=new java.io.ByteArrayOutputStream()){
 var font=new org.apache.pdfbox.pdmodel.font.PDType1Font(org.apache.pdfbox.pdmodel.font.Standard14Fonts.FontName.HELVETICA);
 var lines=new ArrayList<String>();lines.add("AuctionLive | Settled auction results");lines.add("Room: "+room);lines.add("Virtual credits only");lines.add("");
 for(var r:rows(room)){String title=Objects.toString(r.get("title"),"").replaceAll("[^\\x20-\\x7E]","?");lines.add(title.substring(0,Math.min(85,title.length())));lines.add("  "+r.get("status")+" | Credits: "+Objects.toString(r.get("amount"),"0")+" | "+r.get("id"));}
 for(int offset=0;offset<lines.size();offset+=44){
 var page=new org.apache.pdfbox.pdmodel.PDPage(org.apache.pdfbox.pdmodel.common.PDRectangle.A4);document.addPage(page);
 try(var content=new org.apache.pdfbox.pdmodel.PDPageContentStream(document,page)){content.beginText();content.setFont(font,10);content.setLeading(16);content.newLineAtOffset(40,790);for(String line:lines.subList(offset,Math.min(offset+44,lines.size()))){content.showText(line);content.newLine();}content.endText();}
 }
 document.save(bytes);return ResponseEntity.ok().header(HttpHeaders.CONTENT_DISPOSITION,"attachment; filename=auction-results.pdf").contentType(MediaType.APPLICATION_PDF).body(bytes.toByteArray());
 }
 }
 @GetMapping("/teams") public Object teams(Principal p,@PathVariable UUID room){member(p,room);return db.queryForList("SELECT t.name,t.purse,count(tp.lot_id) AS players,coalesce(sum(tp.price),0) AS spent FROM auction_team t LEFT JOIN team_player tp ON tp.team_id=t.id WHERE t.room_id=? GROUP BY t.id ORDER BY t.name",room);}
}
