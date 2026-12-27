-- 17:00–22:30 America/Caracas (UTC-4), every day.
select cron.alter_job(job_id=>jobid,schedule=>'0,30 21-23,0-2 * * *') from cron.job where jobname='observatorio-bcv';
