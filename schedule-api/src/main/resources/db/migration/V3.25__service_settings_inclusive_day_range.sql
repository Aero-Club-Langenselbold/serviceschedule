-- Service settings: day accurate yearly ranges (MM-DD) with an inclusive end.
-- Until now only the first of a month could be chosen and the end was exclusive
-- (from 04-01 to 11-01 = April to October). The end becomes the last day of the
-- previous month, so every existing setting keeps covering the same days.
-- 02-29 stands for the end of February (in years without leap day, too).
UPDATE service_settings SET range_to = CASE range_to
    WHEN '01-01' THEN '12-31'
    WHEN '02-01' THEN '01-31'
    WHEN '03-01' THEN '02-29'
    WHEN '04-01' THEN '03-31'
    WHEN '05-01' THEN '04-30'
    WHEN '06-01' THEN '05-31'
    WHEN '07-01' THEN '06-30'
    WHEN '08-01' THEN '07-31'
    WHEN '09-01' THEN '08-31'
    WHEN '10-01' THEN '09-30'
    WHEN '11-01' THEN '10-31'
    WHEN '12-01' THEN '11-30'
    ELSE range_to
END;
