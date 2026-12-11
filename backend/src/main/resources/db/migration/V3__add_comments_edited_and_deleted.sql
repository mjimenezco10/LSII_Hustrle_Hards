-- Edit and delete comments (Epic 6). edited_at: last time its author changed the text. deleted_at: the comment was
-- deleted but has replies, so its row stays without text, author nor likes to hold them. Both are null for every
-- existing comment.
ALTER TABLE comments ADD COLUMN edited_at timestamp(6) with time zone;
ALTER TABLE comments ADD COLUMN deleted_at timestamp(6) with time zone;
