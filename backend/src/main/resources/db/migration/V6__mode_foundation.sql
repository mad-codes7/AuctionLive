CREATE TABLE settlement_winner (
 lot_id uuid NOT NULL REFERENCES settlement(lot_id), user_id uuid NOT NULL REFERENCES app_user(id),
 price bigint NOT NULL CHECK(price>=0), PRIMARY KEY(lot_id,user_id)
);
CREATE TABLE auction_team (
 id uuid PRIMARY KEY, room_id uuid NOT NULL REFERENCES auction_room(id), owner_id uuid NOT NULL REFERENCES app_user(id),
 name varchar(100) NOT NULL, purse bigint NOT NULL CHECK(purse>=0),
 reserved bigint NOT NULL DEFAULT 0 CHECK(reserved>=0 AND reserved<=purse),
 UNIQUE(room_id,owner_id), UNIQUE(room_id,name)
);
CREATE TABLE auction_player (
 lot_id uuid PRIMARY KEY REFERENCES lot(id), category varchar(60) NOT NULL, stats jsonb NOT NULL DEFAULT '{}'::jsonb
);
CREATE TABLE team_player (
 team_id uuid NOT NULL REFERENCES auction_team(id), lot_id uuid NOT NULL UNIQUE REFERENCES auction_player(lot_id),
 price bigint NOT NULL CHECK(price>=0), PRIMARY KEY(team_id,lot_id)
);
