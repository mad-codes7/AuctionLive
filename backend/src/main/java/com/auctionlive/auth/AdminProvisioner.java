package com.auctionlive.auth;
import java.util.Locale;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
@Component
public class AdminProvisioner implements ApplicationRunner {
 private final JdbcTemplate db;private final String email;
 public AdminProvisioner(JdbcTemplate db,@Value("${auctionlive.bootstrap-admin-email:}") String email){this.db=db;this.email=email.trim().toLowerCase(Locale.ROOT);}
 @Override @Transactional public void run(ApplicationArguments args){
 if(email.isEmpty())return;
 var users=db.queryForList("SELECT id FROM app_user WHERE email=? AND status='ACTIVE' FOR UPDATE",email);
 if(users.isEmpty())throw new IllegalStateException("Configured bootstrap administrator must be an existing active account");
 db.update("INSERT INTO user_role(user_id,role) VALUES (?,'ADMIN') ON CONFLICT DO NOTHING",users.getFirst().get("id"));
 }
}
