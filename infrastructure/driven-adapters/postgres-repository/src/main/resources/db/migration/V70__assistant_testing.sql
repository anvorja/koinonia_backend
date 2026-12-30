-- Whether the super administrator asks without limits of their own. It is on because they are trying it now.
ALTER TABLE assistant.settings ADD COLUMN testing boolean NOT NULL DEFAULT true;
ALTER TABLE assistant.settings ALTER COLUMN testing SET DEFAULT false;
-- Unknown in the changes from before.
ALTER TABLE assistant.settings_change ADD COLUMN testing boolean;
