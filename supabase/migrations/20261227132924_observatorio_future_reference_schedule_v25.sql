create or replace function public.observatorio_fill_reference_rates(p_start date,p_end date)
returns jsonb language plpgsql security invoker set search_path='' as $$
declare official_refs int; binance_refs int; today date := (now() at time zone 'America/Caracas')::date;
begin
 if p_start is null or p_end is null or p_end<p_start or p_end-p_start>400 then raise exception 'Rango inválido'; end if;
 -- Calendar: 2026 SUDEBAN published banking holidays, and the next confirmed New Year holiday.
 with dates as (
   select d::date as d from generate_series(p_start::timestamp,least(p_end,today+7)::timestamp,interval '1 day') d
 ), candidates as (
   select cal.d,m.metric,p.value as prev_value,p.source as prev_source,p.details as prev_details,p.observed_at as prev_at,
     n.value as next_value,n.source as next_source,n.details as next_details,n.observed_at as next_at
   from dates cal cross join (values('bcv'),('euro')) m(metric)
   left join lateral (select o.* from public.observations o where o.metric=m.metric and o.grain='daily'
     and coalesce(o.details->>'reference','false')<>'true' and o.observed_at < cal.d::timestamp at time zone 'America/Caracas'
     order by o.observed_at desc limit 1) p on true
   left join lateral (select o.* from public.observations o where o.metric=m.metric and o.grain='daily'
     and coalesce(o.details->>'reference','false')<>'true' and o.observed_at > cal.d::timestamp at time zone 'America/Caracas'
     order by o.observed_at limit 1) n on true
   where p.value is not null and (cal.d<=today or (n.observed_at is not null and p.details->'next'->>'desde'=to_char(n.observed_at at time zone 'America/Caracas','YYYY-MM-DD'))) and cal.d-(p.observed_at at time zone 'America/Caracas')::date <= 7
     and (
       extract(isodow from cal.d) in (6,7)
       or cal.d=any(array['2026-01-01','2026-01-12','2026-01-19','2026-02-16','2026-02-17','2026-03-19','2026-04-02','2026-04-03','2026-05-01','2026-05-18','2026-06-08','2026-06-24','2026-06-29','2026-07-24','2026-09-14','2026-10-12','2026-10-26','2026-11-23','2026-12-14','2026-12-24','2026-12-25','2026-12-31','2027-01-01']::date[])
       or (n.observed_at is not null and p.details->'next'->>'desde'=to_char(n.observed_at at time zone 'America/Caracas','YYYY-MM-DD')
         and (n.observed_at at time zone 'America/Caracas')::date-cal.d<=7)
     )
     and not exists(select 1 from public.observations o where o.metric=m.metric and o.grain='daily'
       and o.observed_at=cal.d::timestamp at time zone 'America/Caracas' and coalesce(o.details->>'reference','false')<>'true')
 ), picked as (
   select *,next_value is not null and (next_at at time zone 'America/Caracas')::date-d<=7 as use_next from candidates
 )
 insert into public.observations as old(metric,observed_at,value,grain,source,retrieved_at,details)
 select metric,d::timestamp at time zone 'America/Caracas',case when use_next then next_value else prev_value end,'daily',
   case when use_next then next_source else prev_source end, now(),
   jsonb_strip_nulls(jsonb_build_object('reference',true,'reference_policy',case when use_next then 'next_published' else 'carry_forward' end,
      'reference_date',d,'effective_date',((case when use_next then next_at else prev_at end) at time zone 'America/Caracas')::date,
      'source_time',case when use_next then next_details->>'source_time' else prev_details->>'source_time' end,
      'next',case when use_next then null else prev_details->'next' end))
 from picked
 on conflict(metric,observed_at,grain) do update set value=excluded.value,source=excluded.source,retrieved_at=excluded.retrieved_at,details=excluded.details
 where old.details->>'reference'='true' and (old.value is distinct from excluded.value or old.details is distinct from excluded.details);
 get diagnostics official_refs=row_count;
 -- Only create Binance daily records from observed hourly data; never overwrite a verified historical close.
 with newest as (
   select distinct on ((o.observed_at at time zone 'America/Caracas')::date)
     (o.observed_at at time zone 'America/Caracas')::date d,o.*
   from public.observations o where o.metric='binance' and o.grain='hourly'
     and (o.observed_at at time zone 'America/Caracas')::date between p_start and least(p_end,today)
     and o.observed_at<=now() order by (o.observed_at at time zone 'America/Caracas')::date,o.observed_at desc
 )
 insert into public.observations as old(metric,observed_at,value,grain,source,retrieved_at,details)
 select 'binance',d::timestamp at time zone 'America/Caracas',value,'daily',source,now(),
   details||jsonb_build_object('daily_snapshot',true,'reference',true,'reference_policy',case when d=today then 'intraday' else 'last_hourly' end,'sample_at',observed_at)
 from newest
 on conflict(metric,observed_at,grain) do update set value=excluded.value,source=excluded.source,retrieved_at=excluded.retrieved_at,details=excluded.details
 where old.details->>'daily_snapshot'='true' and (old.value is distinct from excluded.value or old.details is distinct from excluded.details);
 get diagnostics binance_refs=row_count;
 return jsonb_build_object('bcv_euro_references',official_refs,'binance_daily_references',binance_refs);
end $$;
revoke all on function public.observatorio_fill_reference_rates(date,date) from public,anon,authenticated;
grant execute on function public.observatorio_fill_reference_rates(date,date) to service_role;

-- Keep future official publications and prefilled references out of today's monthly totals.
create or replace view public.monthly_observations with(security_invoker=true) as
select metric,to_char(observed_at at time zone 'America/Caracas','YYYY-MM') as month,grain,count(*) as samples,min(value) as low,max(value) as high,avg(value) as average,
(array_agg(value order by observed_at asc))[1] as opening,(array_agg(value order by observed_at desc))[1] as closing
from public.observations where observed_at<=now() group by 1,2,3;
-- Existing project job: start at 16:00 Caracas (20:00 UTC), including weekends and holidays.
select cron.alter_job(job_id=>jobid,schedule=>'0,30 20-23,0-2 * * *') from cron.job where jobname='observatorio-bcv';
