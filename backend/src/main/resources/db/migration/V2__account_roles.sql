CREATE TABLE user_role (
 user_id uuid NOT NULL REFERENCES app_user(id) ON DELETE CASCADE,
 role varchar(24) NOT NULL CHECK (role IN ('BIDDER','AUCTIONEER','ADMIN','SPECTATOR')),
 PRIMARY KEY(user_id,role)
);
INSERT INTO user_role(user_id,role) SELECT id,role FROM app_user CROSS JOIN (VALUES ('BIDDER'),('AUCTIONEER'),('SPECTATOR')) AS defaults(role);
