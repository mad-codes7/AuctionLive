package com.auctionlive.event;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.socket.*;
import org.springframework.web.socket.handler.TextWebSocketHandler;
import org.springframework.web.socket.handler.ConcurrentWebSocketSessionDecorator;
@Component
public class RoomSocket extends TextWebSocketHandler {
 private record Subscription(WebSocketSession session,UUID room,String email){}
 private final Map<String,Subscription> clients=new ConcurrentHashMap<>();
 private final JdbcTemplate db;
 private final org.springframework.session.FindByIndexNameSessionRepository<? extends org.springframework.session.Session> sessions;
 private final org.springframework.data.redis.core.StringRedisTemplate redis;
 public RoomSocket(JdbcTemplate db,org.springframework.data.redis.core.StringRedisTemplate redis,org.springframework.session.FindByIndexNameSessionRepository<? extends org.springframework.session.Session> sessions){this.db=db;this.redis=redis;this.sessions=sessions;}
 private boolean sessionValid(WebSocketSession socket){Object id=socket.getAttributes().get(org.springframework.web.socket.server.support.HttpSessionHandshakeInterceptor.HTTP_SESSION_ID_ATTR_NAME);return id instanceof String key && sessions.findById(key)!=null;}
 private String presence(Subscription c){return "auctionlive:presence:"+c.room();}
 private void touch(Subscription c){redis.opsForZSet().add(presence(c),c.email(),System.currentTimeMillis()+20000);redis.expire(presence(c),java.time.Duration.ofMinutes(1));}
 @org.springframework.scheduling.annotation.Scheduled(fixedDelay=5000) public void heartbeat(){for(var entry:clients.entrySet()){var c=entry.getValue();try{if(!sessionValid(c.session())||!allowed(c.room(),c.email())){c.session().close(CloseStatus.POLICY_VIOLATION);clients.remove(entry.getKey());}else touch(c);}catch(Exception e){clients.remove(entry.getKey());try{c.session().close();}catch(Exception ignored){}}}}
 private boolean allowed(UUID room,String email){return db.queryForObject("SELECT count(*) FROM room_member m JOIN app_user u ON u.id=m.user_id WHERE m.room_id=? AND u.email=? AND u.status='ACTIVE'",Long.class,room,email)>0;}
 @Override public void afterConnectionEstablished(WebSocketSession session)throws Exception{
 try{
 if(session.getPrincipal()==null||session.getUri()==null)throw new IllegalArgumentException();
 String query=session.getUri().getRawQuery();if(query==null||!query.startsWith("room="))throw new IllegalArgumentException();
 UUID room=UUID.fromString(query.substring(5));String email=session.getPrincipal().getName();
 if(!sessionValid(session)||!allowed(room,email))throw new IllegalArgumentException();
 var sub=new Subscription(new ConcurrentWebSocketSessionDecorator(session,5000,65536),room,email);touch(sub);clients.put(session.getId(),sub);
 }catch(RuntimeException e){session.close(CloseStatus.POLICY_VIOLATION);}
 }
 @Override public void afterConnectionClosed(WebSocketSession session,CloseStatus status){clients.remove(session.getId());}
 @Override protected void handleTextMessage(WebSocketSession session,TextMessage message)throws Exception{session.close(CloseStatus.POLICY_VIOLATION);}
 public void notifyRoom(UUID room,long version){
 for(var entry:clients.entrySet()){var c=entry.getValue();if(!room.equals(c.room()))continue;
 try{if(!allowed(room,c.email())){c.session().close(CloseStatus.POLICY_VIOLATION);clients.remove(entry.getKey());continue;}
 c.session().sendMessage(new TextMessage("{\"version\":"+version+"}"));
 }catch(Exception e){clients.remove(entry.getKey());try{c.session().close();}catch(Exception ignored){}}
 }
 }
}
