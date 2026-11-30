package com.auctionlive.event;
import java.util.UUID;
import java.nio.charset.StandardCharsets;
import org.springframework.context.annotation.*;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.listener.*;
@Configuration
public class RedisListenerConfig {
 @Bean RedisMessageListenerContainer auctionListener(RedisConnectionFactory factory,RoomSocket socket,org.springframework.messaging.simp.SimpMessagingTemplate messaging){
 var container=new RedisMessageListenerContainer();container.setConnectionFactory(factory);
 container.addMessageListener((message,pattern)->{String[] parts=new String(message.getBody(),StandardCharsets.UTF_8).split(":",2);if(parts.length==2){socket.notifyRoom(UUID.fromString(parts[0]),Long.parseLong(parts[1]));messaging.convertAndSend("/topic/rooms/"+UUID.fromString(parts[0]),java.util.Map.of("version",Long.parseLong(parts[1])));}},new ChannelTopic("auctionlive:room-events"));
 return container;
 }
}
