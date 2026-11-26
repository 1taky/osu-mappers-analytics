ALTER TABLE osu_users
    ADD COLUMN IF NOT EXISTS username                    text,
    ADD COLUMN IF NOT EXISTS country_code                char(2),
    ADD COLUMN IF NOT EXISTS avatar_url                  text,
    ADD COLUMN IF NOT EXISTS join_date                   timestamptz,
    ADD COLUMN IF NOT EXISTS last_visit                  timestamptz,
    ADD COLUMN IF NOT EXISTS is_active                   boolean,
    ADD COLUMN IF NOT EXISTS is_bot                      boolean,
    ADD COLUMN IF NOT EXISTS is_supporter                boolean,
    ADD COLUMN IF NOT EXISTS playmode                    text,
    ADD COLUMN IF NOT EXISTS location                    text,
    ADD COLUMN IF NOT EXISTS interests                   text,
    ADD COLUMN IF NOT EXISTS discord                     text,
    ADD COLUMN IF NOT EXISTS twitter                     text,
    ADD COLUMN IF NOT EXISTS website                     text,
    ADD COLUMN IF NOT EXISTS post_count                  integer,
    ADD COLUMN IF NOT EXISTS kudosu_total                integer,
    ADD COLUMN IF NOT EXISTS page                        text,

    ADD COLUMN IF NOT EXISTS beatmap_playcounts_count    integer,
    ADD COLUMN IF NOT EXISTS favourite_beatmapset_count  integer,
    ADD COLUMN IF NOT EXISTS follower_count              integer,
    ADD COLUMN IF NOT EXISTS graveyard_beatmapset_count  integer,
    ADD COLUMN IF NOT EXISTS guest_beatmapset_count      integer,
    ADD COLUMN IF NOT EXISTS loved_beatmapset_count      integer,
    ADD COLUMN IF NOT EXISTS mapping_follower_count      integer,
    ADD COLUMN IF NOT EXISTS pending_beatmapset_count    integer,
    ADD COLUMN IF NOT EXISTS ranked_beatmapset_count     integer,

    ADD COLUMN IF NOT EXISTS groups                      jsonb,
    ADD COLUMN IF NOT EXISTS account_history             jsonb,
    ADD COLUMN IF NOT EXISTS monthly_playcounts          jsonb,

    ADD COLUMN IF NOT EXISTS profile_synced_at           timestamptz,
    ADD COLUMN IF NOT EXISTS maps_synced_at              timestamptz;

ALTER TABLE beatmapsets
    ADD COLUMN IF NOT EXISTS user_id          bigint,
    ADD COLUMN IF NOT EXISTS creator          text,
    ADD COLUMN IF NOT EXISTS artist           text,
    ADD COLUMN IF NOT EXISTS artist_unicode   text,
    ADD COLUMN IF NOT EXISTS title            text,
    ADD COLUMN IF NOT EXISTS title_unicode    text,
    ADD COLUMN IF NOT EXISTS source           text,
    ADD COLUMN IF NOT EXISTS tags             text,
    ADD COLUMN IF NOT EXISTS status           text,
    ADD COLUMN IF NOT EXISTS genre_id         smallint,
    ADD COLUMN IF NOT EXISTS language_id      smallint,
    ADD COLUMN IF NOT EXISTS bpm              double precision,
    ADD COLUMN IF NOT EXISTS favourite_count  integer,
    ADD COLUMN IF NOT EXISTS play_count       bigint,
    ADD COLUMN IF NOT EXISTS nsfw             boolean,
    ADD COLUMN IF NOT EXISTS video            boolean,
    ADD COLUMN IF NOT EXISTS storyboard       boolean,
    ADD COLUMN IF NOT EXISTS cover_url        text,
    ADD COLUMN IF NOT EXISTS submitted_date   timestamptz,
    ADD COLUMN IF NOT EXISTS ranked_date      timestamptz;

CREATE INDEX IF NOT EXISTS idx_beatmapsets_user_id ON beatmapsets (user_id);

CREATE TABLE IF NOT EXISTS beatmaps (
    osu_beatmap_id      bigint PRIMARY KEY,
    osu_beatmapset_id   bigint NOT NULL REFERENCES beatmapsets (osu_beatmapset_id) ON DELETE CASCADE,
    user_id             bigint,
    version             text,
    mode                text,
    status              text,
    difficulty_rating   double precision,
    total_length        integer,
    hit_length          integer,
    bpm                 double precision,
    cs                  double precision,
    ar                  double precision,
    accuracy            double precision,
    drain               double precision,
    count_circles       integer,
    count_sliders       integer,
    count_spinners      integer,
    max_combo           integer,
    playcount           integer,
    passcount           integer,
    checksum            text,
    last_updated        timestamptz,
    fail_times          jsonb,
    owners              jsonb,
    details_fetched_at  timestamptz,
    created_at          timestamptz NOT NULL DEFAULT now(),
    updated_at          timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX IF NOT EXISTS idx_beatmaps_set  ON beatmaps (osu_beatmapset_id);
CREATE INDEX IF NOT EXISTS idx_beatmaps_user ON beatmaps (user_id);

CREATE TABLE IF NOT EXISTS osu_user_snapshots (
    osu_user_id                 bigint NOT NULL REFERENCES osu_users (osu_user_id) ON DELETE CASCADE,
    snapshot_date               date   NOT NULL DEFAULT current_date,
    taken_at                    timestamptz NOT NULL DEFAULT now(),
    follower_count              integer,
    mapping_follower_count      integer,
    ranked_beatmapset_count     integer,
    loved_beatmapset_count      integer,
    pending_beatmapset_count    integer,
    graveyard_beatmapset_count  integer,
    guest_beatmapset_count      integer,
    favourite_beatmapset_count  integer,
    beatmap_playcounts_count    integer,
    pp                          double precision,
    global_rank                 integer,
    country_rank                integer,
    play_count                  integer,
    hit_accuracy                double precision,
    PRIMARY KEY (osu_user_id, snapshot_date)
);

CREATE TABLE IF NOT EXISTS beatmapset_snapshots (
    osu_beatmapset_id  bigint NOT NULL REFERENCES beatmapsets (osu_beatmapset_id) ON DELETE CASCADE,
    snapshot_date      date   NOT NULL DEFAULT current_date,
    taken_at           timestamptz NOT NULL DEFAULT now(),
    favourite_count    integer,
    play_count         bigint,
    PRIMARY KEY (osu_beatmapset_id, snapshot_date)
);

CREATE INDEX IF NOT EXISTS idx_osu_users_username_prefix ON osu_users (lower(username) text_pattern_ops);

CREATE INDEX IF NOT EXISTS idx_osu_users_ranked_count ON osu_users (ranked_beatmapset_count DESC) WHERE ranked_beatmapset_count > 0;

CREATE INDEX IF NOT EXISTS idx_beatmaps_stars ON beatmaps (difficulty_rating DESC);

CREATE INDEX IF NOT EXISTS idx_beatmapsets_favourites ON beatmapsets (favourite_count DESC);

DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'fk_osu_users_mapper') THEN
        ALTER TABLE osu_users ADD CONSTRAINT fk_osu_users_mapper
            FOREIGN KEY (osu_user_id) REFERENCES ua_mappers (osu_user_id);
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'fk_user_beatmapsets_user') THEN
        ALTER TABLE osu_user_beatmapsets ADD CONSTRAINT fk_user_beatmapsets_user
            FOREIGN KEY (osu_user_id) REFERENCES osu_users (osu_user_id) ON DELETE CASCADE;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'fk_user_beatmapsets_set') THEN
        ALTER TABLE osu_user_beatmapsets ADD CONSTRAINT fk_user_beatmapsets_set
            FOREIGN KEY (osu_beatmapset_id) REFERENCES beatmapsets (osu_beatmapset_id) ON DELETE CASCADE;
    END IF;
END
$$;

CREATE INDEX IF NOT EXISTS idx_osu_user_beatmapsets_set ON osu_user_beatmapsets (osu_beatmapset_id);
