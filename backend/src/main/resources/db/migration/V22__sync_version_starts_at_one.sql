-- Como V21 con la compra: las altas por REST guardaban sync_version = 0, que los clientes sin red
-- reservan para «creado en local y sin subir». Sin tocar updated_at: las versiones publicadas protegen
-- sus copias en 0 y no aplicarían el cambio, y la nueva resuelve las suyas con una descarga completa.
UPDATE recipes SET sync_version = 1 WHERE sync_version = 0;
UPDATE recipe_ingredients SET sync_version = 1 WHERE sync_version = 0;
UPDATE recipe_steps SET sync_version = 1 WHERE sync_version = 0;
UPDATE stock_items SET sync_version = 1 WHERE sync_version = 0;
UPDATE favorite_recipes SET sync_version = 1 WHERE sync_version = 0;
UPDATE family_notes SET sync_version = 1 WHERE sync_version = 0;
