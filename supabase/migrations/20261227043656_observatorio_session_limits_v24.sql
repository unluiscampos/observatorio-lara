create or replace function public.observatorio_session_deadline(p_user uuid,p_session uuid)
returns jsonb language sql stable security definer set search_path = '' as $$
 select jsonb_build_object('deadline_ms',floor(extract(epoch from (s.created_at + interval '24 hours'))*1000),'server_ms',floor(extract(epoch from now())*1000))
 from auth.sessions s where s.id=p_session and s.user_id=p_user and s.created_at + interval '24 hours' > now()
 and (s.not_after is null or s.not_after > now());
$$;
revoke all on function public.observatorio_session_deadline(uuid,uuid) from public,anon,authenticated;
grant execute on function public.observatorio_session_deadline(uuid,uuid) to service_role;
create or replace function public.observatorio_revoke_normal_sessions(p_user uuid)
returns void language sql security definer set search_path = '' as $$
 delete from auth.sessions s using auth.users u
 where s.user_id=p_user and u.id=p_user and u.raw_app_meta_data->>'observatorio_role'='user'
 and u.raw_app_meta_data->>'observatorio_active'='false';
$$;
revoke all on function public.observatorio_revoke_normal_sessions(uuid) from public,anon,authenticated;
grant execute on function public.observatorio_revoke_normal_sessions(uuid) to service_role;
