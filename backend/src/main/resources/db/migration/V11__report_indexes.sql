CREATE INDEX IF NOT EXISTS bid_lot_sequence ON bid(lot_id,sequence);
CREATE INDEX IF NOT EXISTS settlement_created_at ON settlement(created_at);
CREATE INDEX IF NOT EXISTS room_chat_user_time ON room_chat(user_id,created_at);
