ALTER TABLE auction_room ADD CONSTRAINT room_state_valid CHECK(state IN ('DRAFT','SCHEDULED','LOBBY','LIVE','PAUSED','CLOSED','SETTLED','CANCELLED'));
ALTER TABLE lot ADD CONSTRAINT lot_status_valid CHECK(status IN ('QUEUED','LIVE','SOLD','UNSOLD','CANCELLED'));
CREATE UNIQUE INDEX one_live_lot_per_room ON lot(room_id) WHERE status='LIVE';
ALTER TABLE lot ADD COLUMN deadline timestamptz;
ALTER TABLE lot ADD COLUMN current_price bigint CHECK(current_price>=0);
CREATE TABLE bid (
 id uuid PRIMARY KEY, lot_id uuid NOT NULL REFERENCES lot(id), bidder_id uuid NOT NULL REFERENCES app_user(id),
 amount bigint NOT NULL CHECK(amount>0), request_id uuid NOT NULL,
 sequence bigint GENERATED ALWAYS AS IDENTITY UNIQUE, created_at timestamptz NOT NULL DEFAULT now(),
 UNIQUE(bidder_id,request_id)
);
CREATE INDEX bid_lot_sequence_idx ON bid(lot_id,sequence);
CREATE TABLE reservation (
 lot_id uuid NOT NULL REFERENCES lot(id), wallet_id uuid NOT NULL REFERENCES wallet(id),
 amount bigint NOT NULL CHECK(amount>0), PRIMARY KEY(lot_id,wallet_id)
);
CREATE TABLE settlement (
 lot_id uuid PRIMARY KEY REFERENCES lot(id), winner_id uuid REFERENCES app_user(id),
 amount bigint NOT NULL CHECK(amount>=0), created_at timestamptz NOT NULL DEFAULT now()
);
CREATE TABLE outbox_event (
 id uuid PRIMARY KEY, room_id uuid NOT NULL REFERENCES auction_room(id), room_version bigint NOT NULL,
 event_type varchar(64) NOT NULL, payload jsonb NOT NULL, created_at timestamptz NOT NULL DEFAULT now(),
 published_at timestamptz, UNIQUE(room_id,room_version)
);
