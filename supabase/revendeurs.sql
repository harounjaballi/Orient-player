-- ORIENT PLAYER : comptes (super admin, revendeurs, utilisateurs) et points d'activation.
-- À exécuter après schema.sql. Peut être relancé sans perte de données.
--
--   * SUPER    : points illimités, voit tout, crée des comptes et verse des points à n'importe qui
--   * RESELLER : crée des revendeurs et des utilisateurs sous lui, leur verse ses propres points, active des appareils
--   * USER     : active des appareils avec les points reçus
-- Activation : 1 an = 1 point, à vie = 2 points.
-- Les comptes de connexion sont créés par la fonction « comptes » (supabase/functions/comptes).

create table if not exists public.op_accounts (
  id uuid primary key references auth.users (id),
  email text not null,
  name text not null,
  role text not null check (role in ('SUPER', 'RESELLER', 'USER')),
  parent_id uuid references public.op_accounts (id),
  points int not null default 0 check (points >= 0),
  active boolean not null default true,
  created_at timestamptz not null default now()
);
create index if not exists op_accounts_parent_idx on public.op_accounts (parent_id);

-- Journal des points : jamais modifié, il permet de vérifier chaque solde.
create table if not exists public.op_point_moves (
  id bigint generated always as identity primary key,
  kind text not null check (kind in ('VERSEMENT', 'REPRISE', 'ACTIVATION')),
  from_id uuid references public.op_accounts (id),
  to_id uuid references public.op_accounts (id),
  amount int not null check (amount >= 0),
  mac text not null default '',
  plan text not null default '',
  created_at timestamptz not null default now()
);
create index if not exists op_point_moves_from_idx on public.op_point_moves (from_id, id desc);
create index if not exists op_point_moves_to_idx on public.op_point_moves (to_id, id desc);

alter table public.op_devices add column if not exists owner_id uuid references public.op_accounts (id);
alter table public.op_devices add column if not exists blocked_by uuid references public.op_accounts (id);
create index if not exists op_devices_owner_idx on public.op_devices (owner_id);

alter table public.op_accounts enable row level security;
alter table public.op_point_moves enable row level security;
revoke all on public.op_accounts, public.op_point_moves from anon, authenticated;

insert into public.op_accounts (id, email, name, role)
select u.id, lower(u.email), 'Super admin', 'SUPER'
from public.op_admins a join auth.users u on u.id = a.user_id
on conflict (id) do nothing;

-- ---------- Fonctions internes ----------

-- Compte connecté ; refuse un compte inconnu ou suspendu.
create or replace function public.op_me() returns public.op_accounts
language plpgsql stable security definer set search_path = '' as $$
declare a public.op_accounts;
begin
  select * into a from public.op_accounts where id = auth.uid() and active;
  if not found then raise exception 'forbidden' using errcode = '42501'; end if;
  if not public.op_mfa_ok() then raise exception 'mfa_required' using errcode = '42501'; end if;
  return a;
end $$;

-- Ce compte et tous ceux créés sous lui, à tous les niveaux.
create or replace function public.op_tree(p_id uuid) returns setof uuid
language sql stable security definer set search_path = '' as $$
  with recursive t as (
    select id from public.op_accounts where id = p_id
    union
    select a.id from public.op_accounts a join t on a.parent_id = t.id
  ) select id from t
$$;

create or replace function public.op_can_manage(me public.op_accounts, d public.op_devices) returns boolean
language sql stable security definer set search_path = '' as $$
  select me.role = 'SUPER' or coalesce(d.owner_id in (select public.op_tree(me.id)), false)
$$;

-- Un revendeur ne peut pas prendre le client actif d'un autre ; un essai, un appareil expiré ou sans revendeur est libre.
create or replace function public.op_can_activate(me public.op_accounts, d public.op_devices) returns boolean
language sql stable security definer set search_path = '' as $$
  select d.owner_id is null or public.op_can_manage(me, d) or public.op_status(d) = 'EXPIRED'
$$;

-- Appelée par la fonction « comptes » (clé de service) juste après la création du compte de connexion.
create or replace function public.op_register_account(p_id uuid, p_email text, p_name text, p_role text, p_parent uuid) returns jsonb
language plpgsql security definer set search_path = '' as $$
declare v_parent public.op_accounts;
begin
  select * into v_parent from public.op_accounts where id = p_parent and active;
  if not found or v_parent.role not in ('SUPER', 'RESELLER') then return jsonb_build_object('ok', false, 'error', 'forbidden'); end if;
  if p_role is null or p_role not in ('RESELLER', 'USER') then return jsonb_build_object('ok', false, 'error', 'invalid_role'); end if;
  insert into public.op_accounts (id, email, name, role, parent_id)
  values (p_id, lower(trim(p_email)), left(coalesce(nullif(trim(p_name), ''), p_email), 80), p_role, p_parent);
  return jsonb_build_object('ok', true);
end $$;

-- ---------- Panneau : tous les comptes ----------

-- Vrai si le compte connecté peut créer des comptes ; avec p_target, s'il peut gérer ce compte (créé par lui, ou super admin).
create or replace function public.panel_can_manage_account(p_target uuid) returns jsonb
language plpgsql stable security definer set search_path = '' as $$
declare me public.op_accounts := public.op_me();
begin
  return jsonb_build_object('ok', case
    when p_target is null then me.role in ('SUPER', 'RESELLER')
    else exists (select 1 from public.op_accounts a where a.id = p_target and a.role <> 'SUPER'
                 and (me.role = 'SUPER' or a.parent_id = me.id)) end);
end $$;

create or replace function public.panel_overview() returns jsonb
language plpgsql stable security definer set search_path = '' as $$
declare
  me public.op_accounts := public.op_me();
  v_tree uuid[] := array(select public.op_tree(me.id));
begin
  return jsonb_build_object(
    'me', jsonb_build_object('id', me.id, 'email', me.email, 'name', me.name, 'role', me.role, 'points', me.points),
    'accounts', (select coalesce(jsonb_agg(jsonb_build_object(
        'id', a.id, 'email', a.email, 'name', a.name, 'role', a.role, 'points', a.points, 'active', a.active,
        'parent_id', a.parent_id, 'parent_name', p.name, 'created_at', a.created_at,
        'device_count', (select count(*) from public.op_devices d where d.owner_id = a.id)
      ) order by a.created_at desc), '[]'::jsonb)
      from public.op_accounts a left join public.op_accounts p on p.id = a.parent_id
      where a.id <> me.id and (me.role = 'SUPER' or a.id = any (v_tree))),
    'devices', (select coalesce(jsonb_agg(public.op_device_json(d) || jsonb_build_object(
        'device_type', d.device_type, 'last_seen_at', d.last_seen_at, 'created_at', d.created_at,
        'owner_id', d.owner_id, 'owner_name', o.name,
        -- Codes d'accès au site client : seulement pour son propre client.
        'activation_code', case when me.role = 'SUPER' or d.owner_id = me.id then d.activation_code end,
        'device_key', case when me.role = 'SUPER' or d.owner_id = me.id then d.device_key end,
        'playlist_count', (select count(*) from public.op_playlists p where p.mac = d.mac)
      ) order by d.created_at desc), '[]'::jsonb)
      from public.op_devices d left join public.op_accounts o on o.id = d.owner_id
      where me.role = 'SUPER' or d.owner_id = any (v_tree)),
    'moves', (select coalesce(jsonb_agg(jsonb_build_object(
        'id', m.id, 'kind', m.kind, 'from_id', m.from_id, 'from_name', f.name, 'to_id', m.to_id, 'to_name', t.name,
        'amount', m.amount, 'mac', m.mac, 'plan', m.plan, 'created_at', m.created_at) order by m.id desc), '[]'::jsonb)
      from (select * from public.op_point_moves
            where me.role = 'SUPER' or from_id = me.id or to_id = me.id order by id desc limit 200) m
      left join public.op_accounts f on f.id = m.from_id left join public.op_accounts t on t.id = m.to_id));
end $$;

-- Vérifie une adresse MAC avant de dépenser des points.
create or replace function public.panel_find_device(p_mac text) returns jsonb
language plpgsql stable security definer set search_path = '' as $$
declare me public.op_accounts := public.op_me(); d public.op_devices;
begin
  select * into d from public.op_devices where mac = upper(trim(p_mac));
  if not found then return jsonb_build_object('ok', false, 'error', 'not_found'); end if;
  if not public.op_can_activate(me, d) then return jsonb_build_object('ok', false, 'error', 'other_owner'); end if;
  return jsonb_build_object('ok', true, 'device', public.op_device_json(d));
end $$;

create or replace function public.panel_activate(p_mac text, p_plan text, p_client_name text) returns jsonb
language plpgsql security definer set search_path = '' as $$
declare
  me public.op_accounts := public.op_me();
  d public.op_devices;
  v_cost int := case p_plan when 'MONTH_12' then 1 when 'PERMANENT' then 2 end;
begin
  if v_cost is null then return jsonb_build_object('ok', false, 'error', 'invalid_plan'); end if;
  select * into d from public.op_devices where mac = upper(trim(p_mac)) for update;
  if not found then return jsonb_build_object('ok', false, 'error', 'not_found'); end if;
  if not public.op_can_activate(me, d) then return jsonb_build_object('ok', false, 'error', 'other_owner'); end if;
  if d.status = 'BLOCKED' then return jsonb_build_object('ok', false, 'error', 'blocked'); end if;
  if d.plan = 'PERMANENT' and d.status = 'ACTIVE' then return jsonb_build_object('ok', false, 'error', 'already_permanent'); end if;

  if me.role = 'SUPER' then
    v_cost := 0;
  else
    update public.op_accounts set points = points - v_cost where id = me.id and points >= v_cost;
    if not found then return jsonb_build_object('ok', false, 'error', 'no_points'); end if;
  end if;

  -- Le temps restant est conservé pour 1 an.
  update public.op_devices
  set status = 'ACTIVE', plan = p_plan,
      expires_at = case when p_plan = 'PERMANENT' then now() + interval '36500 days'
                        else greatest(now(), coalesce(d.expires_at, now())) + interval '365 days' end,
      client_name = left(coalesce(nullif(trim(p_client_name), ''), client_name), 100),
      owner_id = case when d.owner_id is not null and public.op_can_manage(me, d) then d.owner_id else me.id end
  where mac = d.mac;
  insert into public.op_point_moves (kind, from_id, amount, mac, plan) values ('ACTIVATION', me.id, v_cost, d.mac, p_plan);
  insert into public.op_logs (mac, action, detail, actor) values (d.mac, 'ABONNEMENT', p_plan, me.name);
  return jsonb_build_object('ok', true);
end $$;

create or replace function public.panel_update_device(p_mac text, p_blocked boolean, p_client_name text) returns jsonb
language plpgsql security definer set search_path = '' as $$
declare me public.op_accounts := public.op_me(); d public.op_devices;
begin
  select * into d from public.op_devices where mac = p_mac for update;
  if not found or not public.op_can_manage(me, d) then return jsonb_build_object('ok', false, 'error', 'not_found'); end if;
  -- Un blocage décidé plus haut ne peut pas être levé par le revendeur.
  if p_blocked = false and d.status = 'BLOCKED' and me.role <> 'SUPER'
     and (d.blocked_by is null or d.blocked_by not in (select public.op_tree(me.id))) then
    return jsonb_build_object('ok', false, 'error', 'blocked_above');
  end if;
  update public.op_devices
  set client_name = left(coalesce(p_client_name, client_name), 100),
      status = case when p_blocked is null then status
                    when p_blocked then 'BLOCKED'
                    when status <> 'BLOCKED' then status
                    when expires_at is null then 'PENDING' else 'ACTIVE' end,
      blocked_by = case when p_blocked is null then blocked_by
                        when not p_blocked then null
                        when status = 'BLOCKED' then blocked_by else me.id end
  where mac = p_mac;
  if p_blocked is not null then
    insert into public.op_logs (mac, action, actor)
    values (p_mac, case when p_blocked then 'BLOCAGE' else 'DEBLOCAGE' end, me.name);
  end if;
  return jsonb_build_object('ok', true);
end $$;

-- Verse des points. Un montant négatif reprend des points (super admin seulement, pour corriger une erreur).
create or replace function public.panel_transfer(p_to uuid, p_amount int) returns jsonb
language plpgsql security definer set search_path = '' as $$
declare me public.op_accounts := public.op_me(); v_to public.op_accounts;
begin
  if p_amount is null or p_amount = 0 or abs(p_amount::bigint) > 100000 or (p_amount < 0 and me.role <> 'SUPER') then
    return jsonb_build_object('ok', false, 'error', 'invalid_amount');
  end if;
  select * into v_to from public.op_accounts where id = p_to and role <> 'SUPER' and (me.role = 'SUPER' or parent_id = me.id);
  if not found then return jsonb_build_object('ok', false, 'error', 'not_found'); end if;
  if not v_to.active and p_amount > 0 then return jsonb_build_object('ok', false, 'error', 'suspended'); end if;

  if me.role <> 'SUPER' then
    update public.op_accounts set points = points - p_amount where id = me.id and points >= p_amount;
    if not found then return jsonb_build_object('ok', false, 'error', 'no_points'); end if;
  end if;
  update public.op_accounts set points = points + p_amount where id = v_to.id and points + p_amount >= 0;
  if not found then return jsonb_build_object('ok', false, 'error', 'balance_too_low'); end if;

  if p_amount > 0 then
    insert into public.op_point_moves (kind, from_id, to_id, amount) values ('VERSEMENT', me.id, v_to.id, p_amount);
  else
    insert into public.op_point_moves (kind, from_id, to_id, amount) values ('REPRISE', v_to.id, me.id, -p_amount);
  end if;
  return jsonb_build_object('ok', true);
end $$;

create or replace function public.panel_update_account(p_id uuid, p_active boolean, p_name text) returns jsonb
language plpgsql security definer set search_path = '' as $$
declare me public.op_accounts := public.op_me();
begin
  update public.op_accounts
  set active = coalesce(p_active, active), name = left(coalesce(nullif(trim(p_name), ''), name), 80)
  where id = p_id and role <> 'SUPER' and (me.role = 'SUPER' or parent_id = me.id);
  if not found then return jsonb_build_object('ok', false, 'error', 'not_found'); end if;
  return jsonb_build_object('ok', true);
end $$;

-- ---------- Droits d'exécution ----------

revoke all on function public.op_me(), public.op_tree(uuid), public.op_can_manage(public.op_accounts, public.op_devices),
  public.op_can_activate(public.op_accounts, public.op_devices), public.op_register_account(uuid, text, text, text, uuid),
  public.panel_can_manage_account(uuid), public.panel_overview(), public.panel_find_device(text),
  public.panel_activate(text, text, text), public.panel_update_device(text, boolean, text),
  public.panel_transfer(uuid, int), public.panel_update_account(uuid, boolean, text)
  from public, anon, authenticated;
grant execute on function public.op_register_account(uuid, text, text, text, uuid) to service_role;
grant execute on function public.panel_can_manage_account(uuid), public.panel_overview(), public.panel_find_device(text),
  public.panel_activate(text, text, text), public.panel_update_device(text, boolean, text),
  public.panel_transfer(uuid, int), public.panel_update_account(uuid, boolean, text) to authenticated;
