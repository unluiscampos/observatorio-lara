-- Use for a new isolated project only.
create table if not exists public.observations(metric text not null check(metric in ('bcv','euro','binance','weather')),observed_at timestamptz not null,value numeric not null,grain text not null check(grain in ('daily','hourly')),source text not null,retrieved_at timestamptz not null default now(),details jsonb not null default '{}'::jsonb,primary key(metric,observed_at,grain));
alter table public.observations enable row level security;
revoke all on public.observations from anon,authenticated;
grant select on public.observations to anon,authenticated;
create policy public_read_observations on public.observations for select to anon,authenticated using(true);
create table if not exists public.feed_status(metric text primary key check(metric in ('bcv','euro','binance','weather')),checked_at timestamptz not null,success boolean not null,message text not null);
alter table public.feed_status enable row level security;
revoke all on public.feed_status from anon,authenticated;
grant select on public.feed_status to anon,authenticated;
create policy public_read_status on public.feed_status for select to anon,authenticated using(true);
create or replace view public.latest_observations with(security_invoker=true) as select distinct on(metric) * from public.observations where observed_at<=now() order by metric,observed_at desc,grain desc;
grant select on public.latest_observations to anon,authenticated;
create or replace view public.monthly_observations with(security_invoker=true) as select metric,to_char(observed_at at time zone 'America/Caracas','YYYY-MM') as month,grain,count(*) as samples,min(value) as low,max(value) as high,avg(value) as average,(array_agg(value order by observed_at asc))[1] as opening,(array_agg(value order by observed_at desc))[1] as closing from public.observations group by 1,2,3;
grant select on public.monthly_observations to anon,authenticated;
create extension if not exists pg_cron;
create extension if not exists pg_net with schema extensions;
create extension if not exists supabase_vault with schema vault;
