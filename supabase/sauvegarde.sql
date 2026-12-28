-- ORIENT PLAYER : sauvegarde de chaque nuit, faite par GitHub (.github/workflows/sauvegarde.yml).
-- À exécuter après suivi.sql. Peut être relancé sans perte de données.
-- La base ne connaît que l'empreinte d'un code d'accès : elle ne peut pas ouvrir une sauvegarde.

create table if not exists public.op_backup (
  id int primary key default 1 check (id = 1),
  token_hash text not null default '',
  last_at timestamptz
);
insert into public.op_backup (id) values (1) on conflict do nothing;
alter table public.op_backup enable row level security;
revoke all on public.op_backup from anon, authenticated;

-- Appelée par GitHub avec le code d'accès. Une fois par minute au plus.
create or replace function public.backup_export(p_token text) returns jsonb
language plpgsql security definer set search_path = '' as $$
declare v_last timestamptz;
begin
  select last_at into v_last from public.op_backup
  where id = 1 and token_hash <> '' and token_hash = encode(sha256(convert_to(coalesce(p_token, ''), 'UTF8')), 'hex')
  for update;
  if not found then return jsonb_build_object('ok', false, 'error', 'forbidden'); end if;
  if v_last > now() - interval '1 minute' then return jsonb_build_object('ok', false, 'error', 'too_soon'); end if;
  update public.op_backup set last_at = now() where id = 1;
  return jsonb_build_object('ok', true, 'version', 1, 'made_at', now(),
    'settings', (select coalesce(jsonb_agg(to_jsonb(t)), '[]'::jsonb) from public.op_settings t),
    'accounts', (select coalesce(jsonb_agg(to_jsonb(t)), '[]'::jsonb) from public.op_accounts t),
    'devices', (select coalesce(jsonb_agg(to_jsonb(t)), '[]'::jsonb) from public.op_devices t),
    'playlists', (select coalesce(jsonb_agg(to_jsonb(t)), '[]'::jsonb) from public.op_playlists t),
    'moves', (select coalesce(jsonb_agg(to_jsonb(t)), '[]'::jsonb) from public.op_point_moves t));
end $$;

create or replace function public.admin_backup_status() returns jsonb
language plpgsql stable security definer set search_path = '' as $$
begin
  if not public.op_is_admin() then raise exception 'forbidden' using errcode = '42501'; end if;
  return (select jsonb_build_object('configured', token_hash <> '', 'last_at', last_at) from public.op_backup where id = 1);
end $$;

create or replace function public.admin_set_backup_key(p_hash text) returns jsonb
language plpgsql security definer set search_path = '' as $$
begin
  if not public.op_is_admin() then raise exception 'forbidden' using errcode = '42501'; end if;
  if coalesce(p_hash, '') !~ '^[0-9a-f]{64}$' then return jsonb_build_object('ok', false, 'error', 'invalid_request'); end if;
  update public.op_backup set token_hash = p_hash where id = 1;
  return jsonb_build_object('ok', true);
end $$;

-- Remet seulement ce qui manque : rien de ce qui existe n'est modifié ni effacé.
-- Un compte revendeur ne revient que si son compte de connexion existe encore ; ses appareils reviennent dans tous les cas.
create or replace function public.admin_restore_backup(p_data jsonb) returns jsonb
language plpgsql security definer set search_path = '' as $$
declare v_accounts int; v_devices int; v_playlists int; v_moves int;
begin
  if not public.op_is_admin() then raise exception 'forbidden' using errcode = '42501'; end if;
  if p_data->>'version' is distinct from '1' then return jsonb_build_object('ok', false, 'error', 'invalid_backup'); end if;

  insert into public.op_accounts
  select r.* from jsonb_populate_recordset(null::public.op_accounts, p_data->'accounts') r
  where r.role <> 'SUPER' and exists (select 1 from auth.users u where u.id = r.id)
    and (r.parent_id is null or exists (select 1 from public.op_accounts a where a.id = r.parent_id)
         or exists (select 1 from jsonb_populate_recordset(null::public.op_accounts, p_data->'accounts') p
                    join auth.users u on u.id = p.id where p.id = r.parent_id and p.role <> 'SUPER'))
  on conflict do nothing;
  get diagnostics v_accounts = row_count;

  insert into public.op_devices
  select (jsonb_populate_record(null::public.op_devices, d || jsonb_build_object(
      'owner_id', (select a.id from public.op_accounts a where a.id = (d->>'owner_id')::uuid),
      'blocked_by', (select a.id from public.op_accounts a where a.id = (d->>'blocked_by')::uuid)))).*
  from jsonb_array_elements(p_data->'devices') d
  on conflict do nothing;
  get diagnostics v_devices = row_count;

  insert into public.op_playlists
  select r.* from jsonb_populate_recordset(null::public.op_playlists, p_data->'playlists') r
  where exists (select 1 from public.op_devices d where d.mac = r.mac)
  on conflict do nothing;
  get diagnostics v_playlists = row_count;

  insert into public.op_point_moves overriding system value
  select (jsonb_populate_record(null::public.op_point_moves, m || jsonb_build_object(
      'from_id', (select a.id from public.op_accounts a where a.id = (m->>'from_id')::uuid),
      'to_id', (select a.id from public.op_accounts a where a.id = (m->>'to_id')::uuid)))).*
  from jsonb_array_elements(p_data->'moves') m
  on conflict do nothing;
  get diagnostics v_moves = row_count;
  perform setval(pg_get_serial_sequence('public.op_point_moves', 'id'), greatest((select max(id) from public.op_point_moves), 1));

  return jsonb_build_object('ok', true, 'accounts', v_accounts, 'devices', v_devices, 'playlists', v_playlists, 'moves', v_moves);
end $$;

revoke all on function public.backup_export(text), public.admin_backup_status(), public.admin_set_backup_key(text),
  public.admin_restore_backup(jsonb) from public, anon, authenticated;
grant execute on function public.backup_export(text) to anon;
grant execute on function public.admin_backup_status(), public.admin_set_backup_key(text), public.admin_restore_backup(jsonb) to authenticated;
