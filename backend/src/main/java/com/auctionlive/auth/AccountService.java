package com.auctionlive.auth;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;
@Service
public class AccountService {
 private final JdbcTemplate db; private final PasswordEncoder encoder; private final long grant; private final String dummyHash;
 public AccountService(JdbcTemplate db,PasswordEncoder encoder,@org.springframework.beans.factory.annotation.Value("${auctionlive.starting-credits:50000}") long grant){if(grant<0)throw new IllegalArgumentException("Negative grant");this.db=db;this.encoder=encoder;this.grant=grant;this.dummyHash=encoder.encode(UUID.randomUUID().toString());}
 @Transactional public void register(String email,String password){
 UUID user=UUID.randomUUID(),wallet=UUID.randomUUID();
 try {db.update("INSERT INTO app_user(id,email,password_hash,status) VALUES (?,?,?,?)",user,email,encoder.encode(password),"ACTIVE");}
 catch(DuplicateKeyException e){throw new ResponseStatusException(HttpStatus.CONFLICT,"Account already exists");}
 for(String role:List.of("BIDDER","AUCTIONEER","SPECTATOR")) db.update("INSERT INTO user_role(user_id,role) VALUES (?,?)",user,role);
 db.update("INSERT INTO wallet(id,owner_id,balance) VALUES (?,?,?)",wallet,user,grant);
 db.update("INSERT INTO wallet_ledger(id,wallet_id,amount,type,reference_id) VALUES (?,?,?,?,?)",UUID.randomUUID(),wallet,grant,"INITIAL_GRANT",user);
 }
 public boolean authenticate(String email,String password){
 var hashes=db.query("SELECT password_hash FROM app_user WHERE email=? AND status='ACTIVE'",(rs,n)->rs.getString(1),email);
 boolean matches=encoder.matches(password,hashes.isEmpty()?dummyHash:hashes.getFirst());return !hashes.isEmpty()&&matches;
 }
 public boolean verified(String email){return Boolean.TRUE.equals(db.queryForObject("SELECT email_verified FROM app_user WHERE email=?",Boolean.class,email));}
 public List<String> roles(String email){return db.query("SELECT r.role FROM user_role r JOIN app_user u ON u.id=r.user_id WHERE u.email=? AND u.status=\'ACTIVE\'",(rs,n)->rs.getString(1),email);}
 public Map<String,Object> wallet(String email){return db.queryForMap("SELECT w.balance,w.reserved,w.balance-w.reserved AS available FROM wallet w JOIN app_user u ON u.id=w.owner_id WHERE u.email=?",email);}
}
