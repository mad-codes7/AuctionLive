ALTER TABLE lot ADD COLUMN paused_remaining_ms bigint CHECK(paused_remaining_ms>=0);
