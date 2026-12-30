-- Adds "Himnario y derechos de autor", approved by the lawyer of the church on 2026-12-30. The rest is the text in force,
-- without changes. It says nothing new about the data of anyone, so nobody accepts anything again.
INSERT INTO privacy.policy (version, title, body, renews, published_at)
SELECT version + 1, title, body || E'\n\nHimnario y derechos de autor\n'
    || 'La Primera Iglesia Bautista de Cali ofrece en Koinonía el Himnario Bautista con licencia de Casa Bautista de Publicaciones y de las demás editoriales titulares, para los himnos en español y en inglés que contiene. Las obras de dominio público se ofrecen respetando su autoría y su integridad.'
    || E'\n' || 'Cada himno se muestra completo, con los créditos de sus autores, compositores, traductores y editoriales, y con sus avisos de derechos, sin cambios.'
    || E'\n' || 'El himnario es para leer y cantar en los cultos y en casa. Esta licencia es de la iglesia: no autoriza a copiarlo, venderlo ni publicarlo en otros sitios.'
    || E'\n' || 'Si eres titular de una obra y ves un error en sus créditos, escríbenos a comunicacionespib@gmail.com.', '{}', now()
FROM privacy.policy ORDER BY version DESC LIMIT 1;
