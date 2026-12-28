-- ORIENT PLAYER : rapports de plantage (super admin) et numéro WhatsApp du rappel d'abonnement.
-- À exécuter après notifications.sql. Peut être relancé sans perte de données.

create table if not exists public.op_crashes (
  id bigint generated always as identity primary key,
  mac text not null references public.op_devices (mac) on delete cascade,
  kind text not null check (kind in ('CRASH', 'NATIVE', 'ANR')),
  version text not null,
  android text not null,
  trace text not null,
  happened_at timestamptz not null,
  created_at timestamptz not null default now()
);
create index if not exists op_crashes_mac_idx on public.op_crashes (mac, created_at);
alter table public.op_crashes enable row level security;
revoke all on public.op_crashes from anon, authenticated;

alter table public.op_accounts add column if not exists whatsapp text not null default '';

-- Numéro à montrer au client : celui de son revendeur, sinon celui du super admin.
create or replace function public.op_whatsapp(d public.op_devices) returns text
language sql stable set search_path = '' as $$
  select coalesce(
    (select nullif(a.whatsapp, '') from public.op_accounts a where a.id = d.owner_id and a.active),
    (select nullif(a.whatsapp, '') from public.op_accounts a where a.role = 'SUPER' order by a.created_at limit 1), '')
$$;

-- Même fonction que dans notifications.sql, avec le numéro WhatsApp en plus.
create or replace function public.device_notices(p_mac text, p_secret text) returns jsonb
language plpgsql stable security definer set search_path = '' as $$
declare d public.op_devices;
begin
  if not public.op_device_ok(p_mac, p_secret) then return jsonb_build_object('ok', false, 'error', 'invalid'); end if;
  select * into d from public.op_devices where mac = upper(p_mac);
  return jsonb_build_object('ok', true, 'whatsapp', public.op_whatsapp(d), 'notices', (
    select coalesce(jsonb_agg(jsonb_build_object('id', n.id, 'title', n.title, 'body', n.body) order by n.id), '[]'::jsonb)
    from (select * from public.op_notices n
          where n.expires_at > now() and public.op_notice_for(n, d)
            and not exists (select 1 from public.op_notice_reads r where r.notice_id = n.id and r.mac = d.mac)
          order by n.id desc limit 5) n));
end $$;

-- Un appareil envoie au plus 20 rapports par jour ; les rapports de plus de 60 jours sont effacés.
create or replace function public.device_crash(p_mac text, p_secret text, p_kind text, p_version text, p_android text, p_trace text, p_at_ms bigint) returns jsonb
language plpgsql security definer set search_path = '' as $$
declare v_mac text := upper(p_mac);
begin
  if not public.op_device_ok(p_mac, p_secret) then return jsonb_build_object('ok', false, 'error', 'invalid'); end if;
  if coalesce(p_kind, '') not in ('CRASH', 'NATIVE', 'ANR') or coalesce(p_trace, '') = '' then
    return jsonb_build_object('ok', false, 'error', 'invalid_request');
  end if;
  delete from public.op_crashes where created_at < now() - interval '60 days';
  if (select count(*) from public.op_crashes where mac = v_mac and created_at > now() - interval '1 day') < 20 then
    insert into public.op_crashes (mac, kind, version, android, trace, happened_at)
    values (v_mac, p_kind, left(coalesce(p_version, ''), 40), left(coalesce(p_android, ''), 40), left(p_trace, 8000),
            least(now(), greatest(now() - interval '60 days', to_timestamp(coalesce(p_at_ms, 0) / 1000.0))));
  end if;
  return jsonb_build_object('ok', true);
end $$;

create or replace function public.admin_crashes() returns jsonb
language plpgsql stable security definer set search_path = '' as $$
begin
  if not public.op_is_admin() then raise exception 'forbidden' using errcode = '42501'; end if;
  return (select coalesce(jsonb_agg(jsonb_build_object(
      'id', c.id, 'mac', c.mac, 'client_name', d.client_name, 'model', d.model, 'kind', c.kind, 'version', c.version,
      'android', c.android, 'trace', c.trace, 'happened_at', c.happened_at) order by c.id desc), '[]'::jsonb)
    from (select * from public.op_crashes order by id desc limit 300) c join public.op_devices d on d.mac = c.mac);
end $$;

create or replace function public.admin_delete_crashes(p_ids bigint[]) returns jsonb
language plpgsql security definer set search_path = '' as $$
begin
  if not public.op_is_admin() then raise exception 'forbidden' using errcode = '42501'; end if;
  delete from public.op_crashes where id = any (p_ids);
  return jsonb_build_object('ok', true);
end $$;

create or replace function public.panel_whatsapp() returns text
language plpgsql stable security definer set search_path = '' as $$
declare me public.op_accounts := public.op_me();
begin
  return me.whatsapp;
end $$;

-- Numéro international, chiffres seulement. Vide : aucun numéro.
create or replace function public.panel_set_whatsapp(p_number text) returns jsonb
language plpgsql security definer set search_path = '' as $$
declare
  me public.op_accounts := public.op_me();
  v text := regexp_replace(regexp_replace(coalesce(p_number, ''), '[^0-9]', '', 'g'), '^00', '');
begin
  if v <> '' and (length(v) not between 9 and 15 or left(v, 1) = '0') then
    return jsonb_build_object('ok', false, 'error', 'invalid_whatsapp');
  end if;
  update public.op_accounts set whatsapp = v where id = me.id;
  return jsonb_build_object('ok', true);
end $$;

revoke all on function public.op_whatsapp(public.op_devices), public.device_notices(text, text),
  public.device_crash(text, text, text, text, text, text, bigint), public.admin_crashes(), public.admin_delete_crashes(bigint[]),
  public.panel_whatsapp(), public.panel_set_whatsapp(text) from public, anon, authenticated;
grant execute on function public.device_notices(text, text), public.device_crash(text, text, text, text, text, text, bigint) to anon, authenticated;
grant execute on function public.admin_crashes(), public.admin_delete_crashes(bigint[]), public.panel_whatsapp(), public.panel_set_whatsapp(text) to authenticated;
