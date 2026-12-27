-- Permanent binary storage for validated restaurant and menu images.
-- Prevents uploaded images from disappearing across ephemeral container restarts or redeploys.
CREATE TABLE IF NOT EXISTS uploaded_images (
    filename     VARCHAR(80) PRIMARY KEY,
    content_type VARCHAR(64) NOT NULL,
    size_bytes   BIGINT      NOT NULL CHECK (size_bytes > 0),
    data         BYTEA       NOT NULL,
    created_at   TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

COMMENT ON TABLE uploaded_images IS 'Validated PNG/JPEG/WebP/GIF binaries served via /api/uploads/{filename}';
