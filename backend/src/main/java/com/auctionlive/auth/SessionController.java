package com.auctionlive.auth;
import java.util.*;
import java.security.Principal;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.session.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;
@RestController
@RequestMapping("/api/v1/me")
public class SessionController {
 private final FindByIndexNameSessionRepository<? extends Session> sessions;private final JdbcTemplate db;
 public SessionController(FindByIndexNameSessionRepository<? extends Session> sessions,JdbcTemplate db){this.sessions=sessions;this.db=db;}
 private String handle(String id){return UUID.nameUUIDFromBytes(id.getBytes(java.nio.charset.StandardCharsets.UTF_8)).toString();}
 @GetMapping("/sessions") public Object list(Principal p,HttpServletRequest req){String current=req.getSession().getId();return sessions.findByPrincipalName(p.getName()).values().stream().map(s->Map.of("handle",handle(s.getId()),"created",s.getCreationTime().toString(),"lastAccess",s.getLastAccessedTime().toString(),"current",s.getId().equals(current))).toList();}
 record Revoke(@NotBlank String handle){}
 @PostMapping("/sessions/revoke") public void revoke(Principal p,@Valid @RequestBody Revoke r){sessions.findByPrincipalName(p.getName()).keySet().stream().filter(id->handle(id).equals(r.handle())).findFirst().ifPresent(sessions::deleteById);}
 record Avatar(@NotBlank @Size(max=400000) String png){}
 @PostMapping("/avatar") public void avatar(Principal p,@Valid @RequestBody Avatar a){try{byte[] raw=Base64.getDecoder().decode(a.png());if(raw.length>262144||raw.length<24||java.nio.ByteBuffer.wrap(raw).getLong()!=0x89504e470d0a1a0aL)throw new IllegalArgumentException();var b=java.nio.ByteBuffer.wrap(raw);int w=b.getInt(16),h=b.getInt(20);if(w<1||h<1||w>512||h>512)throw new IllegalArgumentException();var image=javax.imageio.ImageIO.read(new java.io.ByteArrayInputStream(raw));if(image==null||image.getWidth()!=w||image.getHeight()!=h)throw new IllegalArgumentException();var out=new java.io.ByteArrayOutputStream();javax.imageio.ImageIO.write(image,"png",out);if(out.size()>1048576)throw new IllegalArgumentException();db.update("UPDATE app_user SET avatar_png=? WHERE email=?",out.toByteArray(),p.getName());}catch(java.io.IOException|IllegalArgumentException e){throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Invalid PNG");}}
 @GetMapping("/avatar") public Object avatar(Principal p){byte[] bytes=db.queryForObject("SELECT avatar_png FROM app_user WHERE email=?",byte[].class,p.getName());return Map.of("png",bytes==null?"":Base64.getEncoder().encodeToString(bytes));}
 @DeleteMapping("/avatar") public void delete(Principal p){db.update("UPDATE app_user SET avatar_png=NULL WHERE email=?",p.getName());}
}
