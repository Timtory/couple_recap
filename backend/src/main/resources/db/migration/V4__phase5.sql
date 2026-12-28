ALTER TABLE couples
    ADD COLUMN yearly_recap_month smallint NOT NULL DEFAULT 12,
    ADD COLUMN yearly_recap_day smallint NOT NULL DEFAULT 25,
    ADD COLUMN yearly_recap_next_year boolean NOT NULL DEFAULT false,
    ADD COLUMN recap_audio_path text,
    ADD COLUMN recap_audio_mime varchar(64);

CREATE TABLE recaps (
    id uuid PRIMARY KEY,
    couple_id uuid NOT NULL REFERENCES couples (id),
    recap_type varchar(16) NOT NULL,
    year integer NOT NULL,
    quarter smallint,
    period_start date NOT NULL,
    period_end date NOT NULL,
    cutoff_on date NOT NULL,
    partial boolean NOT NULL,
    publish_on date NOT NULL,
    status varchar(20) NOT NULL,
    version integer NOT NULL,
    is_current boolean NOT NULL,
    snapshot jsonb,
    schema_version integer NOT NULL,
    generated_at timestamptz,
    error_message varchar(300),
    triggered_by varchar(16) NOT NULL,
    created_at timestamptz NOT NULL,
    updated_at timestamptz NOT NULL
);

CREATE UNIQUE INDEX recaps_period_version_uk
    ON recaps (couple_id, recap_type, year, COALESCE(quarter, 0), version);

CREATE UNIQUE INDEX recaps_current_uk
    ON recaps (couple_id, recap_type, year, COALESCE(quarter, 0))
    WHERE is_current;

CREATE INDEX recaps_couple_year_idx ON recaps (couple_id, year, recap_type, publish_on);
