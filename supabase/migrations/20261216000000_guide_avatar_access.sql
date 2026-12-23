-- Los avatares de guía se guardan en route-media/<creator_id>/avatar/<archivo>.
-- La política de rutas solo mira el route_id (segundo segmento), así que los avatares
-- necesitan su propia regla de lectura para poder firmarse y mostrarse.

drop policy if exists "Guide avatars readable by signed-in users" on storage.objects;
create policy "Guide avatars readable by signed-in users"
  on storage.objects for select to authenticated
  using (
    bucket_id = 'route-media'
    and (storage.foldername(name))[2] = 'avatar'
  );

