-- Novilha, vitelo, boi e outros. O ddl-auto não recria o CHECK do enum.
-- Não reinicia o Postgres: só alarga a lista aceita em anuncio.categoria_animal.
BEGIN;

DO $$
DECLARE
    nome text;
BEGIN
    FOR nome IN
        SELECT con.conname
        FROM pg_constraint con
        JOIN pg_class rel ON rel.oid = con.conrelid
        WHERE rel.relname = 'anuncio'
          AND con.contype = 'c'
          AND pg_get_constraintdef(con.oid) ILIKE '%categoria_animal%'
    LOOP
        EXECUTE format('ALTER TABLE anuncio DROP CONSTRAINT %I', nome);
    END LOOP;
END $$;

ALTER TABLE anuncio DROP CONSTRAINT IF EXISTS anuncio_categoria_animal_check;
ALTER TABLE anuncio ADD CONSTRAINT anuncio_categoria_animal_check CHECK (categoria_animal IN (
    'BEZERRO', 'GARROTE', 'VACA', 'TOURO', 'NOVILHA', 'VITELO', 'BOI', 'OUTROS'));

COMMIT;
