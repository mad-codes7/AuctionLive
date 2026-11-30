CREATE TABLE auction_room (
 id uuid PRIMARY KEY, owner_id uuid NOT NULL REFERENCES app_user(id),
 title varchar(160) NOT NULL, mode varchar(24) NOT NULL CHECK(mode IN ('ENGLISH','IPL','DUTCH','REVERSE','SEALED','VICKREY','SILENT','MULTI_UNIT')),
 visibility varchar(12) NOT NULL CHECK(visibility IN ('PUBLIC','PRIVATE')),
 state varchar(16) NOT NULL DEFAULT 'DRAFT',
 invite_hash varchar(64), participant_limit integer NOT NULL CHECK(participant_limit BETWEEN 2 AND 500),
 version bigint NOT NULL DEFAULT 0, created_at timestamptz NOT NULL DEFAULT now()
);
CREATE TABLE room_member (
 room_id uuid REFERENCES auction_room(id) ON DELETE CASCADE,
 user_id uuid REFERENCES app_user(id), role varchar(16) NOT NULL CHECK(role IN ('OWNER','BIDDER','SPECTATOR')),
 PRIMARY KEY(room_id,user_id)
);
CREATE TABLE lot (
 id uuid PRIMARY KEY, room_id uuid NOT NULL REFERENCES auction_room(id),
 title varchar(160) NOT NULL, description varchar(4000) NOT NULL,
 base_price bigint NOT NULL CHECK(base_price>0), reserve bigint NOT NULL CHECK(reserve>=0),
 increment bigint NOT NULL CHECK(increment>0), quantity integer NOT NULL CHECK(quantity>0),
 duration_seconds integer NOT NULL CHECK(duration_seconds BETWEEN 10 AND 86400),
 status varchar(16) NOT NULL DEFAULT 'QUEUED', created_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX room_visibility_state_idx ON auction_room(visibility,state);
CREATE INDEX lot_room_idx ON lot(room_id,created_at);
