package com.auctionlive.event;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.socket.config.annotation.*;
@Configuration
@EnableWebSocket
public class WebSocketConfig implements WebSocketConfigurer {
 private final RoomSocket handler;
 public WebSocketConfig(RoomSocket handler){this.handler=handler;}
 @Override public void registerWebSocketHandlers(WebSocketHandlerRegistry registry){var interceptor=new org.springframework.web.socket.server.support.HttpSessionHandshakeInterceptor();interceptor.setCopyAllAttributes(false);interceptor.setCopyHttpSessionId(true);interceptor.setCreateSession(false);registry.addHandler(handler,"/ws").addInterceptors(interceptor);}
}
