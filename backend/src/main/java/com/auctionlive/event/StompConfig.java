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
 private final org.springframework.session.FindByIndexNameSessionRepository<? extends org.springframework.session.Session> sessions;
 public StompConfig(JdbcTemplate db,org.springframework.session.FindByIndexNameSessionRepository<? extends org.springframework.session.Session> sessions){this.db=db;this.sessions=sessions;}
 @Override public void registerStompEndpoints(StompEndpointRegistry registry){var interceptor=new org.springframework.web.socket.server.support.HttpSessionHandshakeInterceptor();interceptor.setCopyAllAttributes(false);interceptor.setCreateSession(false);registry.addEndpoint("/ws/stomp").addInterceptors(interceptor);}
 @Override public void configureMessageBroker(MessageBrokerRegistry registry){registry.enableSimpleBroker("/topic","/queue");registry.setUserDestinationPrefix("/user");}
 private boolean allowed(StompHeaderAccessor a){var attrs=a.getSessionAttributes();Object id=attrs==null?null:attrs.get(org.springframework.web.socket.server.support.HttpSessionHandshakeInterceptor.HTTP_SESSION_ID_ATTR_NAME);return a.getUser()!=null&&id instanceof String key&&sessions.findById(key)!=null;}
 @Override public void configureClientInboundChannel(ChannelRegistration registration){registration.interceptors(new ChannelInterceptor(){
 @Override public Message<?> preSend(Message<?> message,MessageChannel channel){var a=MessageHeaderAccessor.getAccessor(message,StompHeaderAccessor.class);if(a==null||a.getCommand()==null)return message;var cmd=a.getCommand();if(cmd==StompCommand.DISCONNECT||cmd==StompCommand.UNSUBSCRIBE)return message;if(!allowed(a))throw new IllegalArgumentException("Session required");if(cmd==StompCommand.CONNECT)return message;if(cmd!=StompCommand.SUBSCRIBE)throw new IllegalArgumentException("Read-only socket");String dest=a.getDestination();if("/user/queue/notifications".equals(dest))return message;if(dest==null||!dest.startsWith("/topic/rooms/"))throw new IllegalArgumentException("Invalid destination");UUID room=UUID.fromString(dest.substring("/topic/rooms/".length()));if(db.queryForObject("SELECT count(*) FROM room_member m JOIN app_user u ON u.id=m.user_id WHERE m.room_id=? AND u.email=? AND u.status='ACTIVE'",Long.class,room,a.getUser().getName())==0)throw new IllegalArgumentException("Membership required");return message;}
 });}
 @Override public void configureClientOutboundChannel(ChannelRegistration registration){registration.interceptors(new ChannelInterceptor(){
 @Override public Message<?> preSend(Message<?> message,MessageChannel channel){var a=org.springframework.messaging.simp.SimpMessageHeaderAccessor.wrap(message);if(a.getMessageType()!=org.springframework.messaging.simp.SimpMessageType.MESSAGE)return message;var attrs=a.getSessionAttributes();Object id=attrs==null?null:attrs.get(org.springframework.web.socket.server.support.HttpSessionHandshakeInterceptor.HTTP_SESSION_ID_ATTR_NAME);if(!(id instanceof String key)||sessions.findById(key)==null||a.getUser()==null)return null;String dest=a.getDestination();if(dest!=null&&dest.startsWith("/topic/rooms/")){UUID room=UUID.fromString(dest.substring("/topic/rooms/".length()));if(db.queryForObject("SELECT count(*) FROM room_member m JOIN app_user u ON u.id=m.user_id WHERE m.room_id=? AND u.email=? AND u.status='ACTIVE'",Long.class,room,a.getUser().getName())==0)return null;}return message;}
 });}
}
