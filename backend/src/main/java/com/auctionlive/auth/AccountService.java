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
 private final JdbcTemplate db; private final PasswordEncoder encoder;
 public AccountService(JdbcTemplate db,PasswordEncoder encoder){this.db=db;this.encoder=encoder;}
 @Transactional public void register(String email,String password){
 UUID user=UUID.randomUUID(),wallet=UUID.randomUUID();
 try {db.update("INSERT INTO app_user(id,email,password_hash,status) VALUES (?,?,?,?)",user,email,encoder.encode(password),"ACTIVE");}
 catch(DuplicateKeyException e){throw new ResponseStatusException(HttpStatus.CONFLICT,"Account already exists");}
 db.update("INSERT INTO wallet(id,owner_id,balance) VALUES (?,?,?)",wallet,user,50000L);
 db.update("INSERT INTO wallet_ledger(id,wallet_id,amount,type,reference_id) VALUES (?,?,?,?,?)",UUID.randomUUID(),wallet,50000L,"INITIAL_GRANT",user);
 }
 public boolean authenticate(String email,String password){
 var hashes=db.query("SELECT password_hash FROM app_user WHERE email=? AND status='ACTIVE'",(rs,n)->rs.getString(1),email);
 return !hashes.isEmpty() && encoder.matches(password,hashes.getFirst());
 }
 public Map<String,Object> wallet(String email){return db.queryForMap("SELECT w.balance,w.reserved,w.balance-w.reserved AS available FROM wallet w JOIN app_user u ON u.id=w.owner_id WHERE u.email=?",email);}
}
