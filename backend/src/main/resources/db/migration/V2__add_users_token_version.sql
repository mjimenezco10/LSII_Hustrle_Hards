-- users.token_version (session revocation, US-02) is already in V1, but the databases created by an older version, such
-- as the one of the Raspberry Pi, are baselined at V1 without having it: V1 is not run on them and Hibernate, with
-- ddl-auto=validate, would not start. Does nothing in the databases that have the column.
ALTER TABLE users ADD COLUMN IF NOT EXISTS token_version bigint DEFAULT 0 NOT NULL;
