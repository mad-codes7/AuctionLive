CREATE TABLE admin_audit(id uuid PRIMARY KEY,actor_id uuid NOT NULL REFERENCES app_user(id),target_id uuid REFERENCES app_user(id),action varchar(40) NOT NULL,reason varchar(500) NOT NULL,created_at timestamptz NOT NULL DEFAULT now());
CREATE INDEX admin_audit_time ON admin_audit(created_at DESC);
CREATE INDEX wallet_ledger_history ON wallet_ledger(wallet_id,created_at DESC);
