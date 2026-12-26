-- Google replaced the registration tokens with the identifier of the installation (FID), and does not accept the
-- old ones in its place. Each application registers its new one the next time it opens.
DELETE FROM notices.device;
COMMENT ON COLUMN notices.device.token IS 'Firebase Installation ID';
