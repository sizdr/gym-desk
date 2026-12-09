-- ---------- Longitud del prefijo de folio ----------
-- El prefijo se definió como varchar(20), pero su CHECK y la aplicación solo aceptan de 1 a 8 caracteres.
-- El tipo queda igual al límite real. Ningún prefijo guardado pasa de 8 porque el CHECK ya lo impedía.

ALTER TABLE folio_secuencia ALTER COLUMN prefijo TYPE varchar(8);
