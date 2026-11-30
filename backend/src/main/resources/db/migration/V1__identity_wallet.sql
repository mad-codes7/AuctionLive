CREATE TABLE app_user (
 id uuid PRIMARY KEY,
 email varchar(254) NOT NULL UNIQUE,
 password_hash varchar(255) NOT NULL,
 status varchar(24) NOT NULL,
 created_at timestamptz NOT NULL DEFAULT now()
);
CREATE TABLE wallet (
 id uuid PRIMARY KEY,
 owner_id uuid NOT NULL UNIQUE REFERENCES app_user(id),
 balance bigint NOT NULL CHECK (balance >= 0),
 reserved bigint NOT NULL DEFAULT 0 CHECK (reserved >= 0 AND reserved <= balance),
 version bigint NOT NULL DEFAULT 0
);
CREATE TABLE wallet_ledger (
 id uuid PRIMARY KEY,
 wallet_id uuid NOT NULL REFERENCES wallet(id),
 amount bigint NOT NULL,
 type varchar(32) NOT NULL,
 reference_id uuid NOT NULL,
 created_at timestamptz NOT NULL DEFAULT now(),
 UNIQUE(wallet_id,type,reference_id)
);
