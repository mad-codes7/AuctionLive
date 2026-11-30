ALTER TABLE app_user ADD COLUMN email_verified boolean NOT NULL DEFAULT false, ADD COLUMN display_name varchar(80) NOT NULL DEFAULT '';
CREATE TABLE account_token(token_hash varchar(64) PRIMARY KEY,user_id uuid NOT NULL REFERENCES app_user(id) ON DELETE CASCADE,purpose varchar(12) NOT NULL CHECK(purpose IN ('VERIFY','RESET')),expires_at timestamptz NOT NULL);
CREATE INDEX account_token_user ON account_token(user_id,purpose);
