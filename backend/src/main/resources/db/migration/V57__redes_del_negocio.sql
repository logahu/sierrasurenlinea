-- Redes del negocio: su cuenta de Instagram (usuario), su página de Facebook y videos de Instagram
-- (reels o publicaciones, solo el código, separados por «|»; hasta 6). Son datos de contacto del
-- negocio, como WhatsApp y Google Maps.
ALTER TABLE negocio ADD COLUMN instagram VARCHAR(30);
ALTER TABLE negocio ADD COLUMN facebook VARCHAR(200);
ALTER TABLE negocio ADD COLUMN videos_instagram VARCHAR(300);
