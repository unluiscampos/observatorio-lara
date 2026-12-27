create or replace function public.observatorio_verify_cron_key(p_key text)
returns boolean language sql stable security definer set search_path='' as $$
 select coalesce(length(p_key) between 32 and 256 and exists(
   select 1 from vault.decrypted_secrets s where s.name='observatorio_cron_key'
   and extensions.digest(s.decrypted_secret,'sha256')=extensions.digest(p_key,'sha256')
 ),false);
$$;
revoke all on function public.observatorio_verify_cron_key(text) from public,anon,authenticated;
grant execute on function public.observatorio_verify_cron_key(text) to service_role;
