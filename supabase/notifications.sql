-- ORIENT PLAYER : notifications envoyées par le super admin, affichées dans l'application.
-- À exécuter après schema.sql et revendeurs.sql. Peut être relancé sans perte de données.

create table if not exists public.op_notices (
  id bigint generated always as identity primary key,
  title text not null check (length(title) between 1 and 80),
  body text not null check (length(body) between 1 and 500),
  audience text not null check (audience in ('ALL', 'TRIAL', 'EXPIRED', 'ONE')),
  mac text references public.op_devices (mac) on delete cascade,
  created_at timestamptz not null default now(),
  expires_at timestamptz not null,
  check ((audience = 'ONE') = (mac is not null))
);
create index if not exists op_notices_expires_idx on public.op_notices (expires_at);

create table if not exists public.op_notice_reads (
  notice_id bigint not null references public.op_notices (id) on delete cascade,
  mac text not null references public.op_devices (mac) on delete cascade,
  read_at timestamptz not null default now(),
  primary key (notice_id, mac)
);
create index if not exists op_notice_reads_mac_idx on public.op_notice_reads (mac);

alter table public.op_notices enable row level security;
alter table public.op_notice_reads enable row level security;
revoke all on public.op_notices, public.op_notice_reads from anon, authenticated;

create or replace function public.op_notice_for(n public.op_notices, d public.op_devices) returns boolean
language sql stable set search_path = '' as $$
  select case n.audience
    when 'ALL' then true
    when 'ONE' then n.mac = d.mac
    when 'TRIAL' then d.plan = 'TRIAL' and public.op_status(d) = 'ACTIVE'
    when 'EXPIRED' then public.op_status(d) = 'EXPIRED'
    else false end
$$;

-- Notifications encore à afficher sur cet appareil, de la plus ancienne à la plus récente.
create or replace function public.device_notices(p_mac text, p_secret text) returns jsonb
language plpgsql stable security definer set search_path = '' as $$
declare d public.op_devices;
begin
  if not public.op_device_ok(p_mac, p_secret) then return jsonb_build_object('ok', false, 'error', 'invalid'); end if;
  select * into d from public.op_devices where mac = upper(p_mac);
  return jsonb_build_object('ok', true, 'notices', (
    select coalesce(jsonb_agg(jsonb_build_object('id', n.id, 'title', n.title, 'body', n.body) order by n.id), '[]'::jsonb)
    from (select * from public.op_notices n
          where n.expires_at > now() and public.op_notice_for(n, d)
            and not exists (select 1 from public.op_notice_reads r where r.notice_id = n.id and r.mac = d.mac)
          order by n.id desc limit 5) n));
end $$;

-- Le client a fermé la notification.
create or replace function public.device_notice_read(p_mac text, p_secret text, p_id bigint) returns jsonb
language plpgsql security definer set search_path = '' as $$
declare d public.op_devices;
begin
  if not public.op_device_ok(p_mac, p_secret) then return jsonb_build_object('ok', false, 'error', 'invalid'); end if;
  select * into d from public.op_devices where mac = upper(p_mac);
  insert into public.op_notice_reads (notice_id, mac)
  select n.id, d.mac from public.op_notices n where n.id = p_id and public.op_notice_for(n, d)
  on conflict do nothing;
  return jsonb_build_object('ok', true);
end $$;

create or replace function public.admin_notices() returns jsonb
language plpgsql stable security definer set search_path = '' as $$
begin
  if not public.op_is_admin() then raise exception 'forbidden' using errcode = '42501'; end if;
  return (select coalesce(jsonb_agg(jsonb_build_object(
      'id', n.id, 'title', n.title, 'body', n.body, 'audience', n.audience, 'mac', n.mac, 'client_name', d.client_name,
      'created_at', n.created_at, 'expires_at', n.expires_at,
      'read_count', (select count(*) from public.op_notice_reads r where r.notice_id = n.id)) order by n.id desc), '[]'::jsonb)
    from (select * from public.op_notices order by id desc limit 100) n left join public.op_devices d on d.mac = n.mac);
end $$;

create or replace function public.admin_send_notice(p_title text, p_body text, p_audience text, p_mac text, p_days int) returns jsonb
language plpgsql security definer set search_path = '' as $$
declare v_mac text := case when p_audience = 'ONE' then upper(trim(p_mac)) end;
begin
  if not public.op_is_admin() then raise exception 'forbidden' using errcode = '42501'; end if;
  if length(trim(coalesce(p_title, ''))) not between 1 and 80 or length(trim(coalesce(p_body, ''))) not between 1 and 500
     or coalesce(p_audience, '') not in ('ALL', 'TRIAL', 'EXPIRED', 'ONE') or p_days is null or p_days not between 1 and 90 then
    return jsonb_build_object('ok', false, 'error', 'invalid_notice');
  end if;
  if p_audience = 'ONE' and not exists (select 1 from public.op_devices where mac = v_mac) then
    return jsonb_build_object('ok', false, 'error', 'not_found');
  end if;
  delete from public.op_notices where expires_at < now() - interval '90 days';
  insert into public.op_notices (title, body, audience, mac, expires_at)
  values (trim(p_title), trim(p_body), p_audience, v_mac, now() + make_interval(days => p_days));
  return jsonb_build_object('ok', true);
end $$;

create or replace function public.admin_delete_notice(p_id bigint) returns jsonb
language plpgsql security definer set search_path = '' as $$
begin
  if not public.op_is_admin() then raise exception 'forbidden' using errcode = '42501'; end if;
  delete from public.op_notices where id = p_id;
  return jsonb_build_object('ok', true);
end $$;

revoke all on function public.op_notice_for(public.op_notices, public.op_devices), public.device_notices(text, text),
  public.device_notice_read(text, text, bigint), public.admin_notices(), public.admin_send_notice(text, text, text, text, int),
  public.admin_delete_notice(bigint) from public, anon, authenticated;
grant execute on function public.device_notices(text, text), public.device_notice_read(text, text, bigint) to anon, authenticated;
grant execute on function public.admin_notices(), public.admin_send_notice(text, text, text, text, int), public.admin_delete_notice(bigint) to authenticated;
