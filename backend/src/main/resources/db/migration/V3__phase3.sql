ALTER TABLE couples
    ADD COLUMN place_group_radius_m integer DEFAULT 100,
    ADD COLUMN home_latitude numeric(10, 7),
    ADD COLUMN home_longitude numeric(10, 7),
    ADD COLUMN home_label varchar(80);

ALTER TABLE photos
    ADD COLUMN place_id uuid;

CREATE TABLE places (
    id uuid PRIMARY KEY,
    couple_id uuid NOT NULL REFERENCES couples (id),
    name varchar(120) NOT NULL,
    country_code varchar(2),
    country_name varchar(80),
    admin1 varchar(80),
    admin2 varchar(80),
    address varchar(200),
    latitude numeric(10, 7) NOT NULL,
    longitude numeric(10, 7) NOT NULL,
    source varchar(16) NOT NULL,
    geocode_cache_id uuid,
    merged_into_place_id uuid,
    deleted_at timestamptz,
    created_at timestamptz NOT NULL
);

CREATE INDEX places_couple_idx ON places (couple_id);

ALTER TABLE photos
    ADD CONSTRAINT photos_place_fk FOREIGN KEY (place_id) REFERENCES places (id);

CREATE INDEX photos_couple_place_idx ON photos (couple_id, place_id) WHERE deleted_at IS NULL;

CREATE TABLE visits (
    id uuid PRIMARY KEY,
    couple_id uuid NOT NULL REFERENCES couples (id),
    place_id uuid NOT NULL REFERENCES places (id),
    visit_date date NOT NULL,
    CONSTRAINT visits_place_date_uk UNIQUE (place_id, visit_date)
);

CREATE INDEX visits_couple_date_idx ON visits (couple_id, visit_date);

CREATE TABLE geocode_cache (
    id uuid PRIMARY KEY,
    provider varchar(32) NOT NULL,
    latitude_key numeric(8, 4) NOT NULL,
    longitude_key numeric(8, 4) NOT NULL,
    country_code varchar(2),
    country_name varchar(80),
    admin1 varchar(80),
    admin2 varchar(80),
    address varchar(200),
    place_name varchar(120),
    raw_json jsonb NOT NULL,
    fetched_at timestamptz NOT NULL,
    CONSTRAINT geocode_cache_key_uk UNIQUE (provider, latitude_key, longitude_key)
);

ALTER TABLE places
    ADD CONSTRAINT places_geocode_cache_fk FOREIGN KEY (geocode_cache_id) REFERENCES geocode_cache (id);

CREATE TABLE memory_places (
    id uuid PRIMARY KEY,
    memory_id uuid NOT NULL REFERENCES memories (id),
    place_id uuid NOT NULL REFERENCES places (id),
    position integer NOT NULL,
    note varchar(200)
);

CREATE INDEX memory_places_memory_idx ON memory_places (memory_id);
CREATE INDEX memory_places_place_idx ON memory_places (place_id);
