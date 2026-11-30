package com.auctionlive.wallet;
import java.security.Principal;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;
@RestController
@RequestMapping("/api/v1/wallet/ledger")
public class LedgerController {
 private final JdbcTemplate db;
 public LedgerController(JdbcTemplate db){this.db=db;}
 @GetMapping public Object history(Principal p,@RequestParam(defaultValue="0") int offset){return db.queryForList("SELECT l.id,l.amount,l.type,l.reference_id,l.created_at FROM wallet_ledger l JOIN wallet w ON w.id=l.wallet_id JOIN app_user u ON u.id=w.owner_id WHERE u.email=? AND u.status='ACTIVE' ORDER BY l.created_at DESC,l.id LIMIT 100 OFFSET ?",p.getName(),Math.max(0,offset));}
}
