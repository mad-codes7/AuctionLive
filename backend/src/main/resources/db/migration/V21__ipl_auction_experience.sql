ALTER TABLE auction_room
 ADD COLUMN default_team_purse bigint NOT NULL DEFAULT 12000 CHECK(default_team_purse BETWEEN 1000 AND 1000000),
 ADD COLUMN default_lot_duration_seconds integer NOT NULL DEFAULT 12 CHECK(default_lot_duration_seconds BETWEEN 10 AND 3600);
ALTER TABLE auction_team ADD COLUMN manager_name varchar(80);
ALTER TABLE auction_player
 ADD COLUMN set_key varchar(60) NOT NULL DEFAULT 'CUSTOM',
 ADD COLUMN nationality varchar(80),
 ADD COLUMN is_capped boolean NOT NULL DEFAULT true,
 ADD COLUMN player_image_url varchar(1000);
CREATE INDEX auction_player_set_idx ON auction_player(set_key,category);
