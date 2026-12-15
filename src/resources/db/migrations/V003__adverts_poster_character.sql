-- Adverts belong to the poster's character, not the Minecraft account (team rule: key plugin data on the character).
-- posteruuid stays the account UUID; new adverts also store the character UUID here. NULL marks adverts posted before
-- this column existed: every character of the owning account may still see and manage them. Additive and nullable:
-- no rewrite of existing rows, no breaking change for older jars.

ALTER TABLE lom.lom2_adverts
 ADD COLUMN "posterCharacterUuid" text;
