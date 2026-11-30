package com.auctionlive.auth;
import java.security.Principal;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/me/profile")
public class ProfileController {
    private final JdbcTemplate db;
    public ProfileController(JdbcTemplate db) { this.db = db; }
    record Profile(@NotBlank @Size(max=80) String displayName) {}
    @GetMapping
    public Object get(Principal principal) {
        return db.queryForMap("SELECT email,display_name FROM app_user WHERE email=? AND status='ACTIVE'", principal.getName());
    }
    @PostMapping
    public void update(Principal principal, @Valid @RequestBody Profile input) {
        db.update("UPDATE app_user SET display_name=? WHERE email=? AND status='ACTIVE'", input.displayName().trim(), principal.getName());
    }
}
