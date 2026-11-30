ALTER TABLE lot ADD COLUMN started_at timestamptz;
CREATE TABLE supplier_qualification(room_id uuid NOT NULL REFERENCES auction_room(id),user_id uuid NOT NULL REFERENCES app_user(id),PRIMARY KEY(room_id,user_id));
