-- Entry date of a member (Eintrittsdatum), read from Vereinsflieger at the member import; optional.
ALTER TABLE participant ADD COLUMN member_since DATE;
ALTER TABLE participant_aud ADD COLUMN member_since DATE;
