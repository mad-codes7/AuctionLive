package com.auctionlive.auth;
import java.util.List;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;
@Component
public class AuthRateLimiter {
 private final StringRedisTemplate redis;
 private static final DefaultRedisScript<Long> SCRIPT=new DefaultRedisScript<>("local n=redis.call('INCR',KEYS[1]); if n==1 then redis.call('EXPIRE',KEYS[1],ARGV[1]) end; return n",Long.class);
 public AuthRateLimiter(StringRedisTemplate redis){this.redis=redis;}
 public void check(String action,String subject,long limit,long seconds){
 String key="auctionlive:rate:"+action+":"+java.util.UUID.nameUUIDFromBytes(subject.getBytes(java.nio.charset.StandardCharsets.UTF_8));
 Long count;
 try{count=redis.execute(SCRIPT,List.of(key),Long.toString(seconds));}catch(org.springframework.dao.DataAccessException e){throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,"Authentication temporarily unavailable");}
 if(count==null)throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE);
 if(count>limit)throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,"Try again later");
 }
}
