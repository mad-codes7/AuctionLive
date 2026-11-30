package com.auctionlive.event;
import org.springframework.stereotype.Component;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import java.util.Map;
@Component
public class NotificationPush {
 private final JdbcTemplate db;private final SimpMessagingTemplate messaging;
 public NotificationPush(JdbcTemplate db,SimpMessagingTemplate messaging){this.db=db;this.messaging=messaging;}
 @Scheduled(fixedDelay=1000) public void push(){for(var n:db.queryForList("SELECT n.id,u.email FROM auction_notification n JOIN app_user u ON u.id=n.user_id WHERE n.pushed_at IS NULL AND u.status='ACTIVE' ORDER BY n.created_at LIMIT 100")){messaging.convertAndSendToUser((String)n.get("email"),"/queue/notifications",Map.of("refresh",true));db.update("UPDATE auction_notification SET pushed_at=clock_timestamp() WHERE id=?",n.get("id"));}}
}
