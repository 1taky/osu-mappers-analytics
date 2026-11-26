\set QUIET on
SET client_min_messages = warning;

CREATE TEMP TABLE test_results (
    seq serial, id text, requirement text, scenario text, expected text, actual text, ok boolean
);

CREATE FUNCTION pg_temp.expect_err(p_id text, p_req text, p_scenario text, p_state text, p_stmt text,
                                   p_role text DEFAULT NULL) RETURNS void LANGUAGE plpgsql AS $$
DECLARE v_state text; v_msg text; v_actual text;
BEGIN
    BEGIN
        IF p_role IS NOT NULL THEN EXECUTE format('SET LOCAL ROLE %I', p_role); END IF;
        EXECUTE p_stmt;
        v_actual := 'помилки не було';
        RAISE EXCEPTION 'rollback' USING ERRCODE = 'XXRBK';
    EXCEPTION
        WHEN SQLSTATE 'XXRBK' THEN NULL;
        WHEN OTHERS THEN
            GET STACKED DIAGNOSTICS v_state = RETURNED_SQLSTATE, v_msg = MESSAGE_TEXT;
            v_actual := v_state || ': ' || left(v_msg, 110);
    END;
    RESET ROLE;
    INSERT INTO test_results (id, requirement, scenario, expected, actual, ok)
    VALUES (p_id, p_req, p_scenario, 'SQLSTATE ' || p_state, v_actual, v_actual LIKE p_state || '%');
END $$;

CREATE FUNCTION pg_temp.expect_val(p_id text, p_req text, p_scenario text, p_expected text, p_stmts text[],
                                   p_query text, p_role text DEFAULT NULL) RETURNS void LANGUAGE plpgsql AS $$
DECLARE s text; v_actual text;
BEGIN
    BEGIN
        IF p_role IS NOT NULL THEN EXECUTE format('SET LOCAL ROLE %I', p_role); END IF;
        FOREACH s IN ARRAY p_stmts LOOP EXECUTE s; END LOOP;
        RESET ROLE;
        EXECUTE p_query INTO v_actual;
        RAISE EXCEPTION 'rollback' USING ERRCODE = 'XXRBK';
    EXCEPTION
        WHEN SQLSTATE 'XXRBK' THEN NULL;
        WHEN OTHERS THEN v_actual := SQLSTATE || ': ' || left(SQLERRM, 110);
    END;
    RESET ROLE;
    INSERT INTO test_results (id, requirement, scenario, expected, actual, ok)
    VALUES (p_id, p_req, p_scenario, p_expected, v_actual, v_actual IS NOT DISTINCT FROM p_expected);
END $$;

SELECT pg_temp.expect_err('T01', 'BR01', 'У ua_mappers додається мапер з країною PL', '23514',
    $q$INSERT INTO ua_mappers (osu_user_id, username, country_code, first_seen_at, last_seen_at, created_at, updated_at)
       VALUES (999000001, 'test_pl', 'PL', now(), now(), now(), now())$q$);

SELECT pg_temp.expect_err('T02', 'BR02', 'Зв''язок «мапер ↔ карта» з невідомим типом kind = ''foo''', '23514',
    $q$UPDATE osu_user_beatmapsets SET kind = 'foo'
       WHERE (osu_user_id, kind, osu_beatmapset_id) = (SELECT osu_user_id, kind, osu_beatmapset_id FROM osu_user_beatmapsets LIMIT 1)$q$);

SELECT pg_temp.expect_err('T03', 'BR03', 'Статус карти змінюється на значення поза переліком (''deleted'')', '23514',
    $q$UPDATE beatmapsets SET status = 'deleted' WHERE osu_beatmapset_id = (SELECT min(osu_beatmapset_id) FROM beatmapsets)$q$);

SELECT pg_temp.expect_err('T04', 'BR05', 'AR складності = 15 (допустимо 0..10)', '23514',
    $q$UPDATE beatmaps SET ar = 15 WHERE osu_beatmap_id = (SELECT min(osu_beatmap_id) FROM beatmaps)$q$);

SELECT pg_temp.expect_val('T05', 'BR05', 'Граничне значення: CS = 18 (mania, 18 клавіш) допустиме', 'OK',
    ARRAY[$q$UPDATE beatmaps SET cs = 18 WHERE osu_beatmap_id = (SELECT min(osu_beatmap_id) FROM beatmaps)$q$],
    $q$SELECT 'OK'$q$);

SELECT pg_temp.expect_err('T06', 'BR06', 'Від''ємна кількість favourites у карти', '23514',
    $q$UPDATE beatmapsets SET favourite_count = -1 WHERE osu_beatmapset_id = (SELECT min(osu_beatmapset_id) FROM beatmapsets)$q$);

SELECT pg_temp.expect_err('T07', 'BR08', 'Другий мапер з ніком, що відрізняється лише регістром', '23505',
    $q$INSERT INTO ua_mappers (osu_user_id, username, country_code, first_seen_at, last_seen_at, created_at, updated_at)
       SELECT 999000002, upper(username), 'UA', now(), now(), now(), now() FROM ua_mappers WHERE username ~ '[a-z]' LIMIT 1$q$);

SELECT pg_temp.expect_err('T08', 'FK', 'Складність посилається на неіснуючий сет', '23503',
    $q$INSERT INTO beatmaps (osu_beatmap_id, osu_beatmapset_id) VALUES (999000003, 999999999)$q$);

SELECT pg_temp.expect_err('T09', 'FK', 'Видалення мапера зі списку ua_mappers, поки є його профіль у osu_users', '23503',
    $q$DELETE FROM ua_mappers WHERE osu_user_id = (SELECT osu_user_id FROM osu_users LIMIT 1)$q$);

SELECT pg_temp.expect_err('T10', 'PK', 'Другий знімок мапера за ту саму добу', '23505',
    $q$INSERT INTO osu_user_snapshots (osu_user_id, snapshot_date, follower_count)
       SELECT osu_user_id, snapshot_date, 0 FROM osu_user_snapshots LIMIT 1$q$);

SELECT pg_temp.expect_err('T11', 'BR09 / тригер', 'Знімок з датою в майбутньому', '23514',
    $q$INSERT INTO osu_user_snapshots (osu_user_id, snapshot_date, follower_count)
       SELECT osu_user_id, current_date + 1, 0 FROM osu_users LIMIT 1$q$);

SELECT pg_temp.expect_err('T12', 'BR10 / тригер', 'Зміна знімка за минулу добу', '23514',
    $q$UPDATE osu_user_snapshots SET follower_count = follower_count + 1
       WHERE (osu_user_id, snapshot_date) = (SELECT osu_user_id, snapshot_date FROM osu_user_snapshots LIMIT 1)$q$);

SELECT pg_temp.expect_val('T13', 'BR11 / тригер', 'Зміна статусу ranked → graveyard записується в audit_log (старе й нове значення)',
    'ranked->graveyard',
    ARRAY[$q$UPDATE beatmapsets SET status = 'graveyard'
             WHERE osu_beatmapset_id = (SELECT min(osu_beatmapset_id) FROM beatmapsets WHERE status = 'ranked')$q$],
    $q$SELECT (old_data->>'status') || '->' || (new_data->>'status') FROM audit_log
       WHERE table_name = 'beatmapsets' ORDER BY id DESC LIMIT 1$q$);

SELECT pg_temp.expect_val('T14', 'BR11 / тригер', 'Оновлення без зміни статусу (WHEN-умова) НЕ створює запису в audit_log', '0',
    ARRAY[$q$UPDATE beatmapsets SET status = status, favourite_count = favourite_count + 1
             WHERE osu_beatmapset_id = (SELECT min(osu_beatmapset_id) FROM beatmapsets WHERE status = 'ranked')$q$],
    $q$SELECT count(*)::text FROM audit_log$q$);

SELECT pg_temp.expect_val('T15', 'TR1 / тригер', 'updated_at змінюється автоматично, навіть якщо клієнт його не вказав', 'true',
    ARRAY[$q$UPDATE osu_users SET updated_at = '2000-01-01', follower_count = follower_count
             WHERE osu_user_id = (SELECT min(osu_user_id) FROM osu_users)$q$],
    $q$SELECT (updated_at > now() - interval '1 minute')::text FROM osu_users
       WHERE osu_user_id = (SELECT min(osu_user_id) FROM osu_users)$q$);

SELECT pg_temp.expect_val('T16', 'BR12 / тригер + CASCADE', 'Видалення мапера каскадно прибирає знімки й зв''язки, а в audit_log лишається запис',
    'знімків=0; зв''язків=0; аудит=1',
    ARRAY[$q$DELETE FROM osu_users WHERE osu_user_id = 6339790$q$],
    $q$SELECT format('знімків=%s; зв''язків=%s; аудит=%s',
         (SELECT count(*) FROM osu_user_snapshots WHERE osu_user_id = 6339790),
         (SELECT count(*) FROM osu_user_beatmapsets WHERE osu_user_id = 6339790),
         (SELECT count(*) FROM audit_log WHERE table_name = 'osu_users' AND row_pk = '6339790'))$q$);

SELECT pg_temp.expect_val('T17', 'FN2', 'fn_follower_growth: у мапера лише один знімок → NULL', 'NULL',
    ARRAY[]::text[], $q$SELECT coalesce(fn_follower_growth(6339790)::text, 'NULL')$q$);

SELECT pg_temp.expect_err('T18', 'FN2', 'fn_follower_growth: некоректний період (0 днів)', '22023',
    $q$SELECT fn_follower_growth(6339790, 0)$q$);

SELECT pg_temp.expect_err('T19', 'FN2', 'fn_follower_growth: мапера немає в базі', 'P0002',
    $q$SELECT fn_follower_growth(1)$q$);

SELECT pg_temp.expect_val('T20', 'SP1 + FN2', 'sp_take_snapshot створює сьогоднішній знімок; із знімком 5-денної давності (−10 підписників) приріст за 6 днів = 10', '10',
    ARRAY[$q$INSERT INTO osu_user_snapshots (osu_user_id, snapshot_date, follower_count)
             SELECT osu_user_id, current_date - 5, follower_count - 10 FROM osu_users WHERE osu_user_id = 6339790$q$,
          $q$CALL sp_take_snapshot()$q$],
    $q$SELECT fn_follower_growth(6339790, 6)::text$q$);

SELECT pg_temp.expect_val('T21', 'SP1', 'sp_take_snapshot ідемпотентна: повторний виклик у ту саму добу не дублює рядки', 'true',
    ARRAY[$q$CALL sp_take_snapshot()$q$],
    $q$WITH a AS (SELECT count(*) n FROM osu_user_snapshots WHERE snapshot_date = current_date)
       SELECT (SELECT n FROM a) = (SELECT count(*) FROM osu_users WHERE profile_synced_at IS NOT NULL)::bigint FROM a$q$);

SELECT pg_temp.expect_err('T22', 'SP1 / BR10', 'sp_take_snapshot за минулу дату, на яку знімок уже є, заборонена', '23514',
    $q$CALL sp_take_snapshot(date '2026-11-15')$q$);

SELECT pg_temp.expect_val('T23', 'SP2', 'sp_set_status змінює статус сету й усіх його складностей узгоджено', 'сет=loved; складностей з іншим статусом=0',
    ARRAY[$q$DO $x$ DECLARE v bigint; BEGIN
               SELECT min(osu_beatmapset_id) INTO v FROM beatmapsets WHERE status = 'ranked';
               CALL sp_set_status(v, 'loved'); END $x$$q$],
    $q$SELECT format('сет=%s; складностей з іншим статусом=%s', s.status,
         (SELECT count(*) FROM beatmaps b WHERE b.osu_beatmapset_id = s.osu_beatmapset_id AND b.status <> 'loved'))
       FROM beatmapsets s WHERE s.osu_beatmapset_id = (SELECT row_pk::bigint FROM audit_log ORDER BY id DESC LIMIT 1)$q$);

SELECT pg_temp.expect_err('T24', 'SP2', 'sp_set_status для неіснуючої карти', 'P0002',
    $q$CALL sp_set_status(1, 'loved')$q$);

SELECT pg_temp.expect_val('T25', 'NFR / роль analyst', 'role_analyst читає представлення v_mapper_summary', 'true',
    ARRAY[$q$SELECT count(*) FROM v_mapper_summary$q$], $q$SELECT 'true'$q$, 'role_analyst');

SELECT pg_temp.expect_err('T26', 'NFR / роль analyst', 'role_analyst намагається читати таблицю osu_users напряму', '42501',
    $q$SELECT count(*) FROM osu_users$q$, 'role_analyst');

SELECT pg_temp.expect_err('T27', 'NFR / роль analyst', 'role_analyst намагається змінити дані', '42501',
    $q$UPDATE beatmapsets SET status = 'ranked'$q$, 'role_analyst');

SELECT pg_temp.expect_err('T28', 'NFR / роль loader', 'role_loader намагається видалити рядок (DELETE не дозволено)', '42501',
    $q$DELETE FROM beatmaps WHERE osu_beatmap_id = (SELECT min(osu_beatmap_id) FROM beatmaps)$q$, 'role_loader');

SELECT pg_temp.expect_err('T29', 'NFR / роль loader', 'role_loader намагається прочитати audit_log', '42501',
    $q$SELECT count(*) FROM audit_log$q$, 'role_loader');

SELECT pg_temp.expect_val('T30', 'NFR / роль loader + тригер', 'role_loader змінює статус карти; запис в audit_log робить SECURITY DEFINER-тригер', '1',
    ARRAY[$q$UPDATE beatmapsets SET status = 'loved'
             WHERE osu_beatmapset_id = (SELECT min(osu_beatmapset_id) FROM beatmapsets WHERE status = 'ranked')$q$],
    $q$SELECT count(*)::text FROM audit_log$q$, 'role_loader');

SELECT pg_temp.expect_err('T31', 'NFR / роль site_reader', 'site_reader (роль API) намагається вставити дані', '42501',
    $q$INSERT INTO scan_state (name, retry_count, updated_at) VALUES ('x', 0, now())$q$, 'site_reader');

SELECT pg_temp.expect_val('T32', 'NFR / роль site_reader', 'site_reader читає таблиці (потрібно API)', 'true',
    ARRAY[$q$SELECT count(*) FROM osu_users$q$], $q$SELECT 'true'$q$, 'site_reader');

SELECT pg_temp.expect_err('T33', 'BR04', 'Режим гри складності ''ctb'' (допустимі osu, taiko, fruits, mania)', '23514',
    $q$UPDATE beatmaps SET mode = 'ctb' WHERE osu_beatmap_id = (SELECT min(osu_beatmap_id) FROM beatmaps)$q$);

SELECT pg_temp.expect_err('T34', 'BR07', 'Знімок профілю з від''ємною кількістю підписників', '23514',
    $q$INSERT INTO osu_user_snapshots (osu_user_id, snapshot_date, follower_count)
       SELECT osu_user_id, date '2000-01-01', -5 FROM osu_users LIMIT 1$q$);

\set QUIET off
\pset format aligned
\pset border 2
SELECT id, requirement AS "вимога", scenario AS "сценарій", expected AS "очікується", actual AS "фактично",
       CASE WHEN ok THEN 'PASS' ELSE 'FAIL' END AS "вердикт"
FROM test_results ORDER BY seq;

SELECT count(*) AS "усього", count(*) FILTER (WHERE ok) AS "PASS", count(*) FILTER (WHERE NOT ok) AS "FAIL"
FROM test_results;

\if :{?csv}
COPY (SELECT id, requirement, scenario, expected, actual, CASE WHEN ok THEN 'PASS' ELSE 'FAIL' END
      FROM test_results ORDER BY seq) TO STDOUT WITH CSV \g :csv
\endif
