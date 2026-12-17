-- Las altas por REST guardaban sync_version = 0, que los clientes sin red reservan para
-- «creado en local y sin subir». Se pasan a 1 y se marca el cambio para que el pull
-- incremental entregue la versión nueva a los clientes que ya las tenían.
UPDATE shopping_lists SET sync_version = 1, updated_at = CURRENT_TIMESTAMP WHERE sync_version = 0;
UPDATE shopping_list_items SET sync_version = 1, updated_at = CURRENT_TIMESTAMP WHERE sync_version = 0;