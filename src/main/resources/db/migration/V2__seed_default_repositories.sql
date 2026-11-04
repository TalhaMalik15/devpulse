-- The repositories DevPulse tracks out of the box. Because this runs once (not on every
-- startup), untracking one of them is permanent, which the old in-memory version couldn't do.
INSERT INTO tracked_repository (owner, name, full_name_key, tracked_at)
VALUES ('facebook', 'react', 'facebook/react', CURRENT_TIMESTAMP);

INSERT INTO tracked_repository (owner, name, full_name_key, tracked_at)
VALUES ('spring-projects', 'spring-boot', 'spring-projects/spring-boot', CURRENT_TIMESTAMP);

INSERT INTO tracked_repository (owner, name, full_name_key, tracked_at)
VALUES ('microsoft', 'vscode', 'microsoft/vscode', CURRENT_TIMESTAMP);
