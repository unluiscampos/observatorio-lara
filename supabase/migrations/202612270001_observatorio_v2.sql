-- Existing Observatorio Lara project: incremental V2 migration.
create table if not exists public.forecast_daily (
 forecast_date date primary key, high numeric not null, low numeric not null, rain_probability numeric,
 weather_code integer not null, retrieved_at timestamptz not null default now(), source text not null default 'Open-Meteo'
);
alter table public.forecast_daily enable row level security;
revoke all on public.forecast_daily from anon, authenticated;
grant select on public.forecast_daily to anon,authenticated;
drop policy if exists forecast_public_read on public.forecast_daily;
create policy forecast_public_read on public.forecast_daily for select to anon,authenticated using(true);
