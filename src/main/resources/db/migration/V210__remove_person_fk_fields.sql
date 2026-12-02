BEGIN;
-------------------------------------------------------

ALTER TABLE IF EXISTS personrecordservice.person
DROP COLUMN birth_country_code;


ALTER TABLE IF EXISTS personrecordservice.person
DROP COLUMN birth_place;


ALTER TABLE IF EXISTS personrecordservice.person
DROP COLUMN ethnicity_code;
-----------------------------------------------------
COMMIT;
