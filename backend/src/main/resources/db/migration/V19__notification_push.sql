ALTER TABLE auction_notification ADD COLUMN pushed_at timestamptz;
CREATE INDEX notification_pending_push ON auction_notification(created_at) WHERE pushed_at IS NULL;
