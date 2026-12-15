-- Общий ключ уникальности без изменения отображаемого регистра
CREATE FUNCTION mangalog_name_key(value TEXT) RETURNS TEXT
LANGUAGE SQL IMMUTABLE STRICT PARALLEL SAFE AS $$ SELECT translate(lower(regexp_replace(value, '^[[:space:]]+|[[:space:]]+$', '', 'g')), U&'\0410\0411\0412\0413\0414\0415\0401\0416\0417\0418\0419\041A\041B\041C\041D\041E\041F\0420\0421\0422\0423\0424\0425\0426\0427\0428\0429\042A\042B\042C\042D\042E\042F', U&'\0430\0431\0432\0433\0434\0435\0451\0436\0437\0438\0439\043A\043B\043C\043D\043E\043F\0440\0441\0442\0443\0444\0445\0446\0447\0448\0449\044A\044B\044C\044D\044E\044F'); $$;

-- При конфликтах старых данных прекращаем миграцию, ничего не удаляя
DO $$ DECLARE conflicts TEXT; BEGIN
SELECT string_agg(ids, '; ') INTO conflicts FROM (SELECT string_agg(id::text, ', ' ORDER BY id) AS ids FROM manga GROUP BY mangalog_name_key(title) HAVING count(*)>1) duplicates;
IF conflicts IS NOT NULL THEN RAISE EXCEPTION 'Duplicate normalized names in manga, IDs: %. Resolve manually.', conflicts; END IF;
SELECT string_agg(ids, '; ') INTO conflicts FROM (SELECT string_agg(id::text, ', ' ORDER BY id) AS ids FROM authors GROUP BY mangalog_name_key(name) HAVING count(*)>1) duplicates;
IF conflicts IS NOT NULL THEN RAISE EXCEPTION 'Duplicate normalized names in authors, IDs: %. Resolve manually.', conflicts; END IF;
SELECT string_agg(ids, '; ') INTO conflicts FROM (SELECT string_agg(id::text, ', ' ORDER BY id) AS ids FROM genres GROUP BY mangalog_name_key(name) HAVING count(*)>1) duplicates;
IF conflicts IS NOT NULL THEN RAISE EXCEPTION 'Duplicate normalized names in genres, IDs: %. Resolve manually.', conflicts; END IF;
END $$;
CREATE UNIQUE INDEX manga_normalized_unique ON manga(mangalog_name_key(title));
CREATE UNIQUE INDEX authors_normalized_unique ON authors(mangalog_name_key(name));
CREATE UNIQUE INDEX genres_normalized_unique ON genres(mangalog_name_key(name));
