ALTER TABLE auction_room ADD COLUMN sniping_window integer NOT NULL DEFAULT 0 CHECK(sniping_window BETWEEN 0 AND 120), ADD COLUMN extension_seconds integer NOT NULL DEFAULT 0 CHECK(extension_seconds BETWEEN 0 AND 120), ADD COLUMN extension_limit integer NOT NULL DEFAULT 0 CHECK(extension_limit BETWEEN 0 AND 20);
ALTER TABLE lot ADD COLUMN extensions_used integer NOT NULL DEFAULT 0;
CREATE TABLE auction_notification(id uuid PRIMARY KEY,user_id uuid NOT NULL REFERENCES app_user(id),room_id uuid NOT NULL REFERENCES auction_room(id),lot_id uuid REFERENCES lot(id),kind varchar(30) NOT NULL,created_at timestamptz NOT NULL DEFAULT now(),read_at timestamptz);
CREATE INDEX notification_user_time ON auction_notification(user_id,created_at DESC);
CREATE TABLE room_chat(id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,room_id uuid NOT NULL REFERENCES auction_room(id),user_id uuid NOT NULL REFERENCES app_user(id),body varchar(1000) NOT NULL,announcement boolean NOT NULL DEFAULT false,created_at timestamptz NOT NULL DEFAULT now());
CREATE INDEX room_chat_cursor ON room_chat(room_id,id);
CREATE TABLE room_watch(user_id uuid NOT NULL REFERENCES app_user(id),room_id uuid NOT NULL REFERENCES auction_room(id),PRIMARY KEY(user_id,room_id));
