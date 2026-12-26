BEGIN;
-------------------------------------------------------

-- Absolute index into the NOMIS prison number space (see PrisonNumber.kt).
-- 4409559 = 1 prefix (A) * 441 suffixes * 9999 numbers, i.e. starts at C0001AA,
-- well ahead of NOMIS which is still allocating A-prefixed numbers.
CREATE SEQUENCE IF NOT EXISTS personrecordservice.prison_number_sequence
    AS BIGINT
    START WITH 4409559
    MINVALUE 0
    NO CYCLE;

-----------------------------------------------------
COMMIT;
