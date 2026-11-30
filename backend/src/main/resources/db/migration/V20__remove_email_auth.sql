-- Remove email-verification and email-recovery state. Existing user accounts, wallets and auction data are preserved.
DROP TABLE IF EXISTS account_token;
ALTER TABLE app_user DROP COLUMN IF EXISTS email_verified;
