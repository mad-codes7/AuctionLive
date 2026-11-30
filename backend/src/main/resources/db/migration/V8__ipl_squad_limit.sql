ALTER TABLE auction_room ADD COLUMN squad_max integer NOT NULL DEFAULT 25 CHECK(squad_max BETWEEN 1 AND 100);
