CREATE TABLE auto_bid(lot_id uuid NOT NULL REFERENCES lot(id),user_id uuid NOT NULL REFERENCES app_user(id),max_amount bigint NOT NULL CHECK(max_amount BETWEEN 1 AND 1000000000000),created_at timestamptz NOT NULL DEFAULT clock_timestamp(),PRIMARY KEY(lot_id,user_id));
CREATE INDEX auto_bid_priority ON auto_bid(lot_id,max_amount DESC,created_at,user_id);
