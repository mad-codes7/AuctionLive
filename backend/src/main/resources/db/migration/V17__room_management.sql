ALTER TABLE auction_room ADD COLUMN scheduled_at timestamptz, ADD COLUMN password_hash varchar(100), ADD COLUMN category varchar(80) NOT NULL DEFAULT 'General';
ALTER TABLE lot ADD COLUMN category varchar(80) NOT NULL DEFAULT 'General', ADD COLUMN queue_position bigint NOT NULL DEFAULT 0, ADD COLUMN source_lot_id uuid REFERENCES lot(id);
CREATE TABLE lot_photo(id uuid PRIMARY KEY,lot_id uuid NOT NULL REFERENCES lot(id) ON DELETE CASCADE,png bytea NOT NULL);
CREATE TABLE lot_watch(user_id uuid NOT NULL REFERENCES app_user(id),lot_id uuid NOT NULL REFERENCES lot(id) ON DELETE CASCADE,PRIMARY KEY(user_id,lot_id));
CREATE TABLE room_ban(room_id uuid NOT NULL REFERENCES auction_room(id),user_id uuid NOT NULL REFERENCES app_user(id),PRIMARY KEY(room_id,user_id));
CREATE INDEX room_schedule_idx ON auction_room(scheduled_at) WHERE state='SCHEDULED';
