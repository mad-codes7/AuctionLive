package com.auctionlive.event;
import java.util.UUID;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.messaging.*;
import org.springframework.messaging.simp.config.*;
import org.springframework.messaging.simp.stomp.*;
import org.springframework.messaging.support.*;
import org.springframework.web.socket.config.annotation.*;
@Configuration
@EnableWebSocketMessageBroker
public class StompConfig implements WebSocketMessageBrokerConfigurer {
 private final JdbcTemplate db;
 private final org.springframework.data.redis.core.StringRedisTemplate redis;
 private final java.util.concurrent.ConcurrentMap<String,Presence> presence=new java.util.concurrent.ConcurrentHashMap<>();
 private record Presence(UUID room,String email,String session){}
 private record Identity(String email,String session){}
 private final java.util.concurrent.ConcurrentMap<String,Identity> identities=new java.util.concurrent.ConcurrentHashMap<>();
 private void touch(Presence p){String key="auctionlive:presence:"+p.room();redis.opsForZSet().add(key,p.email(),System.currentTimeMillis()+20000);redis.expire(key,java.time.Duration.ofMinutes(1));}
 @org.springframework.scheduling.annotation.Scheduled(fixedDelay=5000) public void refreshPresence(){presence.forEach((id,p)->{try{if(sessions.findById(p.session())==null||db.queryForObject("SELECT count(*) FROM room_member m JOIN app_user u ON u.id=m.user_id WHERE m.room_id=? AND u.email=? AND u.status='ACTIVE'",Long.class,p.room(),p.email())==0)presence.remove(id,p);else touch(p);}catch(RuntimeException e){presence.remove(id,p);}});}
 @org.springframework.context.event.EventListener public void disconnected(org.springframework.web.socket.messaging.SessionDisconnectEvent e){presence.remove(e.getSessionId());identities.remove(e.getSessionId());}
 private final org.springframework.session.FindByIndexNameSessionRepository<? extends org.springframework.session.Session> sessions;
 public StompConfig(JdbcTemplate db,org.springframework.session.FindByIndexNameSessionRepository<? extends org.springframework.session.Session> sessions,org.springframework.data.redis.core.StringRedisTemplate redis){this.db=db;this.sessions=sessions;this.redis=redis;}
 @Override public void registerStompEndpoints(StompEndpointRegistry registry){var interceptor=new org.springframework.web.socket.server.support.HttpSessionHandshakeInterceptor();interceptor.setCopyAllAttributes(false);interceptor.setCreateSession(false);registry.addEndpoint("/ws/stomp").addInterceptors(interceptor);}
 @Override public void configureMessageBroker(MessageBrokerRegistry registry){registry.enableSimpleBroker("/topic","/queue");registry.setUserDestinationPrefix("/user");}
 private boolean allowed(StompHeaderAccessor a){var attrs=a.getSessionAttributes();Object id=attrs==null?null:attrs.get(org.springframework.web.socket.server.support.HttpSessionHandshakeInterceptor.HTTP_SESSION_ID_ATTR_NAME);return a.getUser()!=null&&id instanceof String key&&sessions.findById(key)!=null;}
 @Override public void configureClientInboundChannel(ChannelRegistration registration){registration.interceptors(new ChannelInterceptor(){
 @Override public Message<?> preSend(Message<?> message,MessageChannel channel){var a=MessageHeaderAccessor.getAccessor(message,StompHeaderAccessor.class);if(a==null||a.getCommand()==null)return message;var cmd=a.getCommand();if(cmd==StompCommand.DISCONNECT||cmd==StompCommand.UNSUBSCRIBE)return message;if(!allowed(a))throw new IllegalArgumentException("Session required");if(cmd==StompCommand.CONNECT){identities.put(a.getSessionId(),new Identity(a.getUser().getName(),(String)a.getSessionAttributes().get(org.springframework.web.socket.server.support.HttpSessionHandshakeInterceptor.HTTP_SESSION_ID_ATTR_NAME)));return message;}if(cmd!=StompCommand.SUBSCRIBE)throw new IllegalArgumentException("Read-only socket");String dest=a.getDestination();if("/user/queue/notifications".equals(dest))return message;if(dest==null||!dest.startsWith("/topic/rooms/"))throw new IllegalArgumentException("Invalid destination");UUID room=UUID.fromString(dest.substring("/topic/rooms/".length()));if(db.queryForObject("SELECT count(*) FROM room_member m JOIN app_user u ON u.id=m.user_id WHERE m.room_id=? AND u.email=? AND u.status='ACTIVE'",Long.class,room,a.getUser().getName())==0)throw new IllegalArgumentException("Membership required");var p=new Presence(room,a.getUser().getName(),(String)a.getSessionAttributes().get(org.springframework.web.socket.server.support.HttpSessionHandshakeInterceptor.HTTP_SESSION_ID_ATTR_NAME));touch(p);presence.put(a.getSessionId(),p);return message;}
 });}
 @Override public void configureClientOutboundChannel(ChannelRegistration registration){registration.interceptors(new ChannelInterceptor(){
 @Override public Message<?> preSend(Message<?> message,MessageChannel channel){var a=org.springframework.messaging.simp.SimpMessageHeaderAccessor.wrap(message);if(a.getMessageType()!=org.springframework.messaging.simp.SimpMessageType.MESSAGE)return message;var identity=a.getSessionId()==null?null:identities.get(a.getSessionId());if(identity==null||sessions.findById(identity.session())==null)return null;if(db.queryForObject("SELECT count(*) FROM app_user WHERE email=? AND status='ACTIVE'",Long.class,identity.email())==0)return null;String dest=a.getDestination();if(dest!=null&&dest.startsWith("/topic/rooms/")){UUID room=UUID.fromString(dest.substring("/topic/rooms/".length()));if(db.queryForObject("SELECT count(*) FROM room_member m JOIN app_user u ON u.id=m.user_id WHERE m.room_id=? AND u.email=? AND u.status='ACTIVE'",Long.class,room,identity.email())==0)return null;}return message;}
 });}
}
