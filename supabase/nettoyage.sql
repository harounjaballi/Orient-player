-- ORIENT PLAYER : nettoyage automatique des essais abandonnés. À exécuter après revendeurs.sql ; peut être relancé.
-- Chaque nuit, supprime les appareils dont l'essai est expiré depuis 30 jours, jamais activés, sans playlist,
-- et qui n'ont pas ouvert l'application pendant ces 30 jours. Un appareil bloqué est conservé.

-- Empreinte des essais déjà consommés : un appareil supprimé qui revient ne reçoit pas un second essai gratuit.
create table if not exists public.op_used_trials (
  secret_hash text primary key,
  expired_at timestamptz not null
);
alter table public.op_used_trials enable row level security;
revoke all on public.op_used_trials from anon, authenticated;

create or replace function public.op_cleanup_trials() returns int
language plpgsql security definer set search_path = '' as $$
declare v_macs text[];
begin
  select array_agg(mac) into v_macs from (
    select d.mac from public.op_devices d
    where d.plan = 'TRIAL' and d.status = 'ACTIVE' and d.owner_id is null
      and d.expires_at < now() - interval '30 days'
      and d.last_seen_at < now() - interval '30 days'
      and not exists (select 1 from public.op_playlists p where p.mac = d.mac)
      and not exists (select 1 from public.op_logs l where l.mac = d.mac and l.action = 'ABONNEMENT')
      and not exists (select 1 from public.op_point_moves m where m.mac = d.mac)
    for update of d skip locked
  ) t;
  if v_macs is null then return 0; end if;

  insert into public.op_used_trials (secret_hash, expired_at)
  select secret_hash, expires_at from public.op_devices where mac = any (v_macs)
  on conflict (secret_hash) do nothing;
  delete from public.op_logs where mac = any (v_macs);
  delete from public.op_devices where mac = any (v_macs);
  insert into public.op_logs (mac, action, detail, actor)
  values ('', 'NETTOYAGE', cardinality(v_macs)::text || ' essai(s) abandonné(s)', 'Automatique');
  return cardinality(v_macs);
end $$;

create or replace function public.op_no_second_trial() returns trigger
language plpgsql security definer set search_path = '' as $$
declare v_expired timestamptz;
begin
  select expired_at into v_expired from public.op_used_trials where secret_hash = new.secret_hash;
  if found and new.plan = 'TRIAL' then new.expires_at := v_expired; end if;
  return new;
end $$;

drop trigger if exists op_no_second_trial on public.op_devices;
create trigger op_no_second_trial before insert on public.op_devices
  for each row execute function public.op_no_second_trial();

revoke all on function public.op_cleanup_trials(), public.op_no_second_trial() from public, anon, authenticated;

-- Tous les jours à 3 h 17 UTC.
create extension if not exists pg_cron;
select cron.schedule('orient-nettoyage-essais', '17 3 * * *', 'select public.op_cleanup_trials()');
