-- ORIENT PLAYER : base Supabase (appareils, playlists, abonnements)
-- À exécuter dans Supabase > SQL Editor. Peut être relancé sans perte de données.
--
-- Principe : la clé publique (anon) ne donne accès à AUCUNE table.
--   * l'app Android passe par device_*  (MAC + secret de l'installation)
--   * le site client passe par client_* (MAC + clé appareil, bloqué après 5 erreurs)
--   * le dashboard passe par admin_*    (compte Supabase inscrit dans op_admins)

create table if not exists public.op_settings (
  id int primary key default 1 check (id = 1),
  trial_days int not null default 15 check (trial_days between 0 and 365)
);
insert into public.op_settings (id) values (1) on conflict do nothing;

create table if not exists public.op_admins (
  user_id uuid primary key references auth.users (id) on delete cascade
);

create table if not exists public.op_devices (
  mac text primary key check (mac ~ '^([0-9A-F]{2}:){5}[0-9A-F]{2}$'),
  secret_hash text not null,
  device_key text not null,
  activation_code text not null,
  client_name text not null default '',
  model text not null default '',
  device_type text not null default '',
  status text not null default 'PENDING' check (status in ('PENDING', 'ACTIVE', 'BLOCKED')),
  plan text not null default '',
  expires_at timestamptz,
  created_at timestamptz not null default now(),
  last_seen_at timestamptz not null default now(),
  failed_logins int not null default 0,
  locked_until timestamptz
);

create table if not exists public.op_playlists (
  id uuid primary key default gen_random_uuid(),
  mac text not null references public.op_devices (mac) on delete cascade,
  name text not null,
  protocol text not null check (protocol in ('M3U', 'XTREAM', 'STALKER')),
  server_url text not null,
  username text not null default '',
  password text not null default '',
  stalker_mac text not null default '',
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);
create index if not exists op_playlists_mac_idx on public.op_playlists (mac);
-- PIN facultatif d'une playlist : sur le site, il protège sa lecture, sa modification et sa suppression.
alter table public.op_playlists add column if not exists pin_hash text;
alter table public.op_playlists add column if not exists pin_failures int not null default 0;
alter table public.op_playlists add column if not exists pin_locked_until timestamptz;

create table if not exists public.op_logs (
  id bigint generated always as identity primary key,
  mac text not null,
  action text not null,
  detail text not null default '',
  actor text not null,
  created_at timestamptz not null default now()
);
create index if not exists op_logs_created_idx on public.op_logs (created_at desc);

create table if not exists public.op_messages (
  id bigint generated always as identity primary key,
  name text not null,
  contact text not null,
  mac text not null default '',
  message text not null,
  created_at timestamptz not null default now()
);

alter table public.op_settings enable row level security;
alter table public.op_admins enable row level security;
alter table public.op_devices enable row level security;
alter table public.op_playlists enable row level security;
alter table public.op_logs enable row level security;
alter table public.op_messages enable row level security;

revoke all on public.op_settings, public.op_admins, public.op_devices, public.op_playlists, public.op_logs,
  public.op_messages from anon, authenticated;

-- Retire l'accès public de l'ancien script, s'il a été exécuté dans ce projet.
drop policy if exists "Allow public API access to devices" on public.devices;
drop policy if exists "Allow public API access to playlists" on public.playlists;
drop policy if exists "Allow public API access to activation_logs" on public.activation_logs;

-- ---------- Fonctions internes (non appelables par l'API) ----------

create or replace function public.op_hash(p_text text) returns text
language sql immutable set search_path = '' as $$
  select encode(sha256(convert_to(p_text, 'UTF8')), 'hex')
$$;

create or replace function public.op_status(d public.op_devices) returns text
language sql stable set search_path = '' as $$
  select case when d.status = 'ACTIVE' and coalesce(d.expires_at, 'infinity') < now() then 'EXPIRED' else d.status end
$$;

create or replace function public.op_playlists_json(p_mac text) returns jsonb
language sql stable set search_path = '' as $$
  select coalesce(jsonb_agg(jsonb_build_object(
    'id', id, 'name', name, 'protocol', protocol, 'server_url', server_url,
    'username', username, 'password', password, 'stalker_mac', stalker_mac
  ) order by created_at), '[]'::jsonb)
  from public.op_playlists where mac = p_mac
$$;

-- Playlists vues du site : une playlist protégée n'y montre que son nom et son type tant que le PIN n'est pas donné.
create or replace function public.op_client_playlists_json(p_mac text) returns jsonb
language sql stable set search_path = '' as $$
  select coalesce(jsonb_agg(case when pin_hash is not null
    then jsonb_build_object('id', id, 'name', name, 'protocol', protocol, 'protected', true)
    else jsonb_build_object('id', id, 'name', name, 'protocol', protocol, 'protected', false, 'server_url', server_url,
      'username', username, 'password', password, 'stalker_mac', stalker_mac) end order by created_at), '[]'::jsonb)
  from public.op_playlists where mac = p_mac
$$;

-- Vérifie le PIN d'une playlist. 5 erreurs = 15 minutes de blocage pour cette playlist.
create or replace function public.op_pin_check(p_mac text, p_id uuid, p_pin text) returns text
language plpgsql set search_path = '' as $$
declare p public.op_playlists;
begin
  select * into p from public.op_playlists where id = p_id and mac = p_mac for update;
  if not found then return 'not_found'; end if;
  if p.pin_hash is null then return 'ok'; end if;
  if p.pin_locked_until > now() then return 'pin_locked'; end if;
  if p.pin_hash = public.op_hash(p.id || ':' || coalesce(p_pin, '')) then
    if p.pin_failures > 0 then
      update public.op_playlists set pin_failures = 0, pin_locked_until = null where id = p.id;
    end if;
    return 'ok';
  end if;
  update public.op_playlists
  set pin_failures = case when p.pin_failures >= 4 then 0 else p.pin_failures + 1 end,
      pin_locked_until = case when p.pin_failures >= 4 then now() + interval '15 minutes' end
  where id = p.id;
  return 'wrong_pin';
end $$;

create or replace function public.op_device_json(d public.op_devices) returns jsonb
language sql stable set search_path = '' as $$
  select jsonb_build_object(
    'mac', d.mac, 'client_name', d.client_name, 'model', d.model,
    'status', public.op_status(d), 'plan', d.plan,
    'expires_at_ms', coalesce((extract(epoch from d.expires_at) * 1000)::bigint, 0))
$$;

create or replace function public.op_save_playlist(
  p_mac text, p_actor text, p_id uuid, p_name text, p_protocol text, p_server_url text,
  p_username text, p_password text, p_stalker_mac text
) returns jsonb
language plpgsql set search_path = '' as $$
declare
  v_id uuid := p_id;
  v_url text := trim(coalesce(p_server_url, ''));
  v_name text := left(coalesce(nullif(trim(p_name), ''), 'Ma playlist'), 80);
begin
  if p_protocol is null or p_protocol not in ('M3U', 'XTREAM', 'STALKER') then
    return jsonb_build_object('ok', false, 'error', 'invalid_protocol');
  end if;
  if v_url !~* '^https?://[^[:space:]]+$' or length(v_url) > 2000 then
    return jsonb_build_object('ok', false, 'error', 'invalid_url');
  end if;
  if p_protocol = 'XTREAM' and (coalesce(p_username, '') = '' or coalesce(p_password, '') = '') then
    return jsonb_build_object('ok', false, 'error', 'missing_credentials');
  end if;

  if v_id is null then
    if (select count(*) from public.op_playlists where mac = p_mac) >= 20 then
      return jsonb_build_object('ok', false, 'error', 'too_many_playlists');
    end if;
    insert into public.op_playlists (mac, name, protocol, server_url, username, password, stalker_mac)
    values (p_mac, v_name, p_protocol, v_url, left(coalesce(p_username, ''), 200),
            left(coalesce(p_password, ''), 200), left(coalesce(p_stalker_mac, ''), 40))
    returning id into v_id;
  else
    update public.op_playlists
    set name = v_name, protocol = p_protocol, server_url = v_url,
        username = left(coalesce(p_username, ''), 200), password = left(coalesce(p_password, ''), 200),
        stalker_mac = left(coalesce(p_stalker_mac, ''), 40), updated_at = now()
    where id = v_id and mac = p_mac;
    if not found then
      return jsonb_build_object('ok', false, 'error', 'not_found');
    end if;
  end if;
  insert into public.op_logs (mac, action, detail, actor) values (p_mac, 'PLAYLIST', v_name, p_actor);
  return jsonb_build_object('ok', true, 'id', v_id);
end $$;

create or replace function public.op_delete_playlist(p_mac text, p_actor text, p_id uuid) returns jsonb
language plpgsql set search_path = '' as $$
declare v_name text;
begin
  delete from public.op_playlists where id = p_id and mac = p_mac returning name into v_name;
  if found then
    insert into public.op_logs (mac, action, detail, actor) values (p_mac, 'PLAYLIST_SUPPRIMEE', v_name, p_actor);
  end if;
  return jsonb_build_object('ok', true);
end $$;

create or replace function public.op_device_ok(p_mac text, p_secret text) returns boolean
language sql stable set search_path = '' as $$
  select exists (select 1 from public.op_devices
                 where mac = upper(p_mac) and secret_hash = public.op_hash(p_secret))
$$;

-- Vérifie MAC + clé appareil. 5 erreurs = 15 minutes de blocage pour cette MAC.
create or replace function public.op_client_check(p_mac text, p_key text) returns text
language plpgsql set search_path = '' as $$
declare d public.op_devices;
begin
  select * into d from public.op_devices where mac = upper(trim(p_mac)) for update;
  if not found then return 'invalid'; end if;
  if d.locked_until > now() then return 'locked'; end if;
  if d.device_key = trim(p_key) then
    if d.failed_logins > 0 then
      update public.op_devices set failed_logins = 0, locked_until = null where mac = d.mac;
    end if;
    return 'ok';
  end if;
  update public.op_devices
  set failed_logins = case when d.failed_logins >= 4 then 0 else d.failed_logins + 1 end,
      locked_until = case when d.failed_logins >= 4 then now() + interval '15 minutes' end
  where mac = d.mac;
  return 'invalid';
end $$;

-- Double authentification : si le compte l'a activée, le mot de passe seul ne donne accès à rien.
create or replace function public.op_mfa_ok() returns boolean
language sql stable security definer set search_path = '' as $$
  select coalesce(auth.jwt() ->> 'aal', '') = 'aal2'
      or not exists (select 1 from auth.mfa_factors where user_id = auth.uid() and status = 'verified')
$$;

create or replace function public.op_is_admin() returns boolean
language sql stable security definer set search_path = '' as $$
  select public.op_mfa_ok() and exists (select 1 from public.op_admins where user_id = auth.uid())
$$;

-- ---------- App Android ----------

-- Nouveaux appareils de la dernière heure, pour limiter les robots. L'adresse IP n'est gardée que hachée, une heure.
create table if not exists public.op_new_devices (
  id bigint generated always as identity primary key,
  ip_hash text,
  created_at timestamptz not null default now()
);
create index if not exists op_new_devices_created_idx on public.op_new_devices (created_at);
alter table public.op_new_devices enable row level security;
revoke all on public.op_new_devices from anon, authenticated;

-- Limites : 10 nouveaux appareils par heure et par adresse IP, 200 par heure au total.
create or replace function public.op_allow_new_device() returns boolean
language plpgsql security definer set search_path = '' as $$
declare
  -- Ajoutée par Cloudflare : le visiteur ne peut pas la falsifier.
  v_ip text := nullif(current_setting('request.headers', true), '')::json ->> 'cf-connecting-ip';
  v_hash text;
  v_total int;
  v_same int;
begin
  -- Une box IPv6 dispose de milliards d'adresses : on compte par réseau /64.
  if v_ip like '%:%' then v_ip := network(set_masklen(v_ip::inet, 64))::text; end if;
  v_hash := public.op_hash(v_ip);
  perform pg_advisory_xact_lock(hashtext('op_allow_new_device'));
  delete from public.op_new_devices where created_at < now() - interval '1 hour';
  select count(*), count(*) filter (where ip_hash = v_hash) into v_total, v_same from public.op_new_devices;
  if v_total >= 200 or v_same >= 10 then return false; end if;
  insert into public.op_new_devices (ip_hash) values (v_hash);
  return true;
end $$;

create or replace function public.device_sync(
  p_mac text, p_secret text, p_code text, p_key text, p_model text, p_type text
) returns jsonb
language plpgsql security definer set search_path = '' as $$
declare
  d public.op_devices;
  v_mac text := upper(trim(p_mac));
  v_trial int;
begin
  if v_mac is null or v_mac !~ '^([0-9A-F]{2}:){5}[0-9A-F]{2}$' or length(coalesce(p_secret, '')) < 32
     or coalesce(p_key, '') !~ '^[0-9]{6}$' then
    return jsonb_build_object('ok', false, 'error', 'invalid_request');
  end if;

  -- Un appareil déjà enregistré n'est jamais limité. Le texte est affiché tel quel par l'application.
  if not exists (select 1 from public.op_devices where mac = v_mac) and not public.op_allow_new_device() then
    return jsonb_build_object('ok', false, 'error', 'trop de nouveaux appareils, réessayez dans une heure');
  end if;

  select trial_days into v_trial from public.op_settings where id = 1;
  insert into public.op_devices (mac, secret_hash, device_key, activation_code, model, device_type, status, plan, expires_at)
  values (v_mac, public.op_hash(p_secret), p_key, left(coalesce(p_code, ''), 20), left(coalesce(p_model, ''), 100),
          left(coalesce(p_type, ''), 60),
          case when v_trial > 0 then 'ACTIVE' else 'PENDING' end,
          case when v_trial > 0 then 'TRIAL' else '' end,
          case when v_trial > 0 then now() + make_interval(days => v_trial) end)
  on conflict (mac) do nothing;
  if found then
    insert into public.op_logs (mac, action, detail, actor)
    values (v_mac, 'NOUVEL_APPAREIL', left(coalesce(p_model, ''), 100), 'Application');
  end if;

  select * into d from public.op_devices where mac = v_mac;
  if d.secret_hash <> public.op_hash(p_secret) then
    return jsonb_build_object('ok', false, 'error', 'mac_conflict');
  end if;
  update public.op_devices set last_seen_at = now(), model = left(coalesce(p_model, model), 100) where mac = v_mac;

  return jsonb_build_object('ok', true, 'device', public.op_device_json(d),
    'playlists', case when public.op_status(d) = 'ACTIVE' then public.op_playlists_json(v_mac) end);
end $$;

create or replace function public.device_save_playlist(
  p_mac text, p_secret text, p_name text, p_protocol text, p_server_url text,
  p_username text, p_password text, p_stalker_mac text
) returns jsonb
language plpgsql security definer set search_path = '' as $$
begin
  if not public.op_device_ok(p_mac, p_secret) then
    return jsonb_build_object('ok', false, 'error', 'unauthorized');
  end if;
  return public.op_save_playlist(upper(p_mac), 'Application', null, p_name, p_protocol, p_server_url,
                                 p_username, p_password, p_stalker_mac);
end $$;

create or replace function public.device_delete_playlist(p_mac text, p_secret text, p_id uuid) returns jsonb
language plpgsql security definer set search_path = '' as $$
begin
  if not public.op_device_ok(p_mac, p_secret) then
    return jsonb_build_object('ok', false, 'error', 'unauthorized');
  end if;
  return public.op_delete_playlist(upper(p_mac), 'Application', p_id);
end $$;

-- ---------- Site client ----------

create or replace function public.client_login(p_mac text, p_key text) returns jsonb
language plpgsql security definer set search_path = '' as $$
declare v text := public.op_client_check(p_mac, p_key); d public.op_devices;
begin
  if v <> 'ok' then return jsonb_build_object('ok', false, 'error', v); end if;
  select * into d from public.op_devices where mac = upper(trim(p_mac));
  return jsonb_build_object('ok', true, 'device', public.op_device_json(d), 'playlists', public.op_client_playlists_json(d.mac));
end $$;

create or replace function public.client_unlock_playlist(p_mac text, p_key text, p_id uuid, p_pin text) returns jsonb
language plpgsql security definer set search_path = '' as $$
declare v text := public.op_client_check(p_mac, p_key);
begin
  if v = 'ok' then v := public.op_pin_check(upper(trim(p_mac)), p_id, p_pin); end if;
  if v <> 'ok' then return jsonb_build_object('ok', false, 'error', v); end if;
  return jsonb_build_object('ok', true, 'playlist', (
    select jsonb_build_object('id', id, 'name', name, 'protocol', protocol, 'protected', pin_hash is not null,
      'server_url', server_url, 'username', username, 'password', password, 'stalker_mac', stalker_mac)
    from public.op_playlists where id = p_id));
end $$;

-- p_pin : PIN actuel. p_new_pin : null le garde, '' le retire, 4 chiffres le changent.
drop function if exists public.client_save_playlist(text, text, uuid, text, text, text, text, text, text);
create or replace function public.client_save_playlist(
  p_mac text, p_key text, p_id uuid, p_name text, p_protocol text, p_server_url text,
  p_username text, p_password text, p_stalker_mac text, p_pin text default null, p_new_pin text default null
) returns jsonb
language plpgsql security definer set search_path = '' as $$
declare v text := public.op_client_check(p_mac, p_key); r jsonb;
begin
  if v = 'ok' and p_id is not null then v := public.op_pin_check(upper(trim(p_mac)), p_id, p_pin); end if;
  if v <> 'ok' then return jsonb_build_object('ok', false, 'error', v); end if;
  if p_new_pin <> '' and p_new_pin !~ '^[0-9]{4}$' then return jsonb_build_object('ok', false, 'error', 'invalid_pin'); end if;
  r := public.op_save_playlist(upper(trim(p_mac)), 'Site client', p_id, p_name, p_protocol, p_server_url,
                               p_username, p_password, p_stalker_mac);
  if (r ->> 'ok')::boolean and p_new_pin is not null then
    update public.op_playlists
    set pin_hash = case when p_new_pin <> '' then public.op_hash(id || ':' || p_new_pin) end, pin_failures = 0, pin_locked_until = null
    where id = (r ->> 'id')::uuid;
  end if;
  return r;
end $$;

drop function if exists public.client_delete_playlist(text, text, uuid);
create or replace function public.client_delete_playlist(p_mac text, p_key text, p_id uuid, p_pin text default null) returns jsonb
language plpgsql security definer set search_path = '' as $$
declare v text := public.op_client_check(p_mac, p_key);
begin
  if v = 'ok' then v := public.op_pin_check(upper(trim(p_mac)), p_id, p_pin); end if;
  if v <> 'ok' then return jsonb_build_object('ok', false, 'error', v); end if;
  return public.op_delete_playlist(upper(trim(p_mac)), 'Site client', p_id);
end $$;

-- Formulaire de contact du site. Au plus 30 messages par heure, pour qu'un robot ne remplisse pas la base.
create or replace function public.client_contact(p_name text, p_contact text, p_mac text, p_message text) returns jsonb
language plpgsql security definer set search_path = '' as $$
begin
  if trim(coalesce(p_name, '')) = '' or trim(coalesce(p_contact, '')) = '' or trim(coalesce(p_message, '')) = '' then
    return jsonb_build_object('ok', false, 'error', 'invalid_message');
  end if;
  if (select count(*) from public.op_messages where created_at > now() - interval '1 hour') >= 30 then
    return jsonb_build_object('ok', false, 'error', 'too_many');
  end if;
  insert into public.op_messages (name, contact, mac, message)
  values (left(trim(p_name), 80), left(trim(p_contact), 120), left(upper(trim(coalesce(p_mac, ''))), 17), left(trim(p_message), 2000));
  return jsonb_build_object('ok', true);
end $$;

-- ---------- Dashboard admin ----------

create or replace function public.admin_overview() returns jsonb
language plpgsql security definer set search_path = '' as $$
begin
  if not public.op_is_admin() then raise exception 'forbidden' using errcode = '42501'; end if;
  return jsonb_build_object(
    'trial_days', (select trial_days from public.op_settings where id = 1),
    'devices', (select coalesce(jsonb_agg(public.op_device_json(d) || jsonb_build_object(
        'activation_code', d.activation_code, 'device_key', d.device_key, 'device_type', d.device_type,
        'last_seen_at', d.last_seen_at, 'created_at', d.created_at,
        'playlist_count', (select count(*) from public.op_playlists p where p.mac = d.mac)
      ) order by d.created_at desc), '[]'::jsonb) from public.op_devices d),
    'logs', (select coalesce(jsonb_agg(to_jsonb(l) order by l.id desc), '[]'::jsonb)
             from (select * from public.op_logs order by id desc limit 100) l),
    'messages', (select coalesce(jsonb_agg(to_jsonb(m) order by m.id desc), '[]'::jsonb)
                 from (select * from public.op_messages order by id desc limit 200) m));
end $$;

-- Offre Supabase choisie dans le panneau : la base ne peut pas la lire elle-même.
alter table public.op_settings add column if not exists server_plan text not null default 'FREE';

-- Utilisation du serveur, pour la page Capacité du super admin.
create or replace function public.admin_capacity() returns jsonb
language plpgsql stable security definer set search_path = '' as $$
begin
  if not public.op_is_admin() then raise exception 'forbidden' using errcode = '42501'; end if;
  return jsonb_build_object(
    'plan', (select server_plan from public.op_settings where id = 1),
    'db_bytes', pg_database_size(current_database()),
    'accounts', (select count(*) from auth.users),
    'playlists', (select count(*) from public.op_playlists),
    'devices', (select count(*) from public.op_devices),
    'devices_month', (select count(*) from public.op_devices where last_seen_at > now() - interval '30 days'),
    'devices_week_new', (select count(*) from public.op_devices where created_at > now() - interval '7 days'),
    -- L'application contacte le serveur toutes les 15 minutes quand elle est ouverte.
    'devices_online', (select count(*) from public.op_devices where last_seen_at > now() - interval '16 minutes'));
end $$;

create or replace function public.admin_set_server_plan(p_plan text) returns jsonb
language plpgsql security definer set search_path = '' as $$
begin
  if not public.op_is_admin() then raise exception 'forbidden' using errcode = '42501'; end if;
  if p_plan is null or p_plan not in ('FREE', 'PRO') then return jsonb_build_object('ok', false, 'error', 'invalid_plan'); end if;
  update public.op_settings set server_plan = p_plan where id = 1;
  return jsonb_build_object('ok', true);
end $$;

create or replace function public.admin_delete_message(p_id bigint) returns jsonb
language plpgsql security definer set search_path = '' as $$
begin
  if not public.op_is_admin() then raise exception 'forbidden' using errcode = '42501'; end if;
  delete from public.op_messages where id = p_id;
  return jsonb_build_object('ok', true);
end $$;

create or replace function public.admin_set_subscription(p_mac text, p_plan text) returns jsonb
language plpgsql security definer set search_path = '' as $$
declare
  d public.op_devices;
  v_days int := case p_plan when 'TRIAL' then 7 when 'MONTH_1' then 30 when 'MONTH_3' then 90
                            when 'MONTH_6' then 180 when 'MONTH_12' then 365 when 'PERMANENT' then 36500 end;
begin
  if not public.op_is_admin() then raise exception 'forbidden' using errcode = '42501'; end if;
  if v_days is null then return jsonb_build_object('ok', false, 'error', 'invalid_plan'); end if;
  select * into d from public.op_devices where mac = p_mac for update;
  if not found then return jsonb_build_object('ok', false, 'error', 'not_found'); end if;
  -- Le temps restant est conservé, sauf pour une activation permanente.
  update public.op_devices
  set status = 'ACTIVE', plan = p_plan,
      expires_at = case when p_plan = 'PERMANENT' then now() else greatest(now(), coalesce(d.expires_at, now())) end
                   + make_interval(days => v_days)
  where mac = p_mac;
  insert into public.op_logs (mac, action, detail, actor) values (p_mac, 'ABONNEMENT', p_plan, 'Admin');
  return jsonb_build_object('ok', true);
end $$;

create or replace function public.admin_update_device(p_mac text, p_blocked boolean, p_client_name text) returns jsonb
language plpgsql security definer set search_path = '' as $$
begin
  if not public.op_is_admin() then raise exception 'forbidden' using errcode = '42501'; end if;
  update public.op_devices
  set client_name = left(coalesce(p_client_name, client_name), 100),
      status = case when p_blocked is null then status
                    when p_blocked then 'BLOCKED'
                    when status <> 'BLOCKED' then status
                    when expires_at is null then 'PENDING' else 'ACTIVE' end
  where mac = p_mac;
  if not found then return jsonb_build_object('ok', false, 'error', 'not_found'); end if;
  if p_blocked is not null then
    insert into public.op_logs (mac, action, actor)
    values (p_mac, case when p_blocked then 'BLOCAGE' else 'DEBLOCAGE' end, 'Admin');
  end if;
  return jsonb_build_object('ok', true);
end $$;

create or replace function public.admin_delete_device(p_mac text) returns jsonb
language plpgsql security definer set search_path = '' as $$
begin
  if not public.op_is_admin() then raise exception 'forbidden' using errcode = '42501'; end if;
  delete from public.op_devices where mac = p_mac;
  insert into public.op_logs (mac, action, actor) values (p_mac, 'SUPPRESSION', 'Admin');
  return jsonb_build_object('ok', true);
end $$;

create or replace function public.admin_set_trial_days(p_days int) returns jsonb
language plpgsql security definer set search_path = '' as $$
begin
  if not public.op_is_admin() then raise exception 'forbidden' using errcode = '42501'; end if;
  update public.op_settings set trial_days = greatest(0, least(coalesce(p_days, 0), 365)) where id = 1;
  return jsonb_build_object('ok', true);
end $$;

-- ---------- Droits d'exécution ----------

do $$
declare f record;
begin
  for f in
    select p.oid::regprocedure as sig, p.proname as name
    from pg_proc p join pg_namespace n on n.oid = p.pronamespace
    where n.nspname = 'public' and (p.proname like 'op\_%' or p.proname like 'device\_%'
          or p.proname like 'client\_%' or p.proname like 'admin\_%')
      and p.proname = any (array['op_hash','op_mfa_ok','op_allow_new_device','op_status','op_playlists_json','op_device_json','op_save_playlist',
        'op_delete_playlist','op_device_ok','op_client_check','op_is_admin','device_sync','device_save_playlist',
        'device_delete_playlist','op_client_playlists_json','op_pin_check','client_unlock_playlist','client_login','client_save_playlist','client_delete_playlist','admin_overview',
        'admin_set_subscription','admin_update_device','admin_delete_device','admin_set_trial_days',
        'client_contact','admin_delete_message','admin_capacity','admin_set_server_plan'])
  loop
    execute format('revoke all on function %s from public, anon, authenticated', f.sig);
    if f.name like 'device\_%' or f.name like 'client\_%' then
      execute format('grant execute on function %s to anon, authenticated', f.sig);
    elsif f.name like 'admin\_%' then
      execute format('grant execute on function %s to authenticated', f.sig);
    end if;
  end loop;
end $$;

-- ---------- Premier administrateur ----------
-- 1. Supabase > Authentication > Users > Add user (votre e-mail et un mot de passe)
-- 2. Remplacez l'e-mail ci-dessous et exécutez la ligne :
-- insert into public.op_admins select id from auth.users where email = 'vous@exemple.com';
