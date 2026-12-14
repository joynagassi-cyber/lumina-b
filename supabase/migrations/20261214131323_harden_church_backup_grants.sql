-- Durcissement des droits du projet Lumina Cloud Backups.
--
-- 1) Supabase accorde par défaut tous les privilèges de table à anon et
--    authenticated dans le schéma public. L'application n'accède aux tables
--    que via des RPC SECURITY DEFINER et des lectures RLS : on retire donc
--    les écritures directes et tous les droits d'anon.
-- 2) Les fonctions recréées par DROP/CREATE (workspace 3 arguments,
--    invitations éditeur) repartent avec EXECUTE PUBLIC par défaut selon le
--    projet : on réémet explicitement les REVOKE/GRANT attendus.
-- 3) On ajoute les index des clés étrangères et des requêtes courantes.

-- ---------------------------------------------------------------------------
-- Tables : privilèges minimaux
-- ---------------------------------------------------------------------------
revoke all on table public.church_cloud_workspaces from anon;
revoke all on table public.church_cloud_members from anon;
revoke all on table public.church_cloud_invites from anon;
revoke all on table public.cloud_backup_manifests from anon;
revoke all on table public.cloud_backup_heads from anon;

revoke insert, update, delete, truncate, references, trigger
  on table public.church_cloud_workspaces from authenticated;
revoke insert, update, delete, truncate, references, trigger
  on table public.church_cloud_members from authenticated;
revoke all on table public.church_cloud_invites from authenticated;
revoke insert, update, delete, truncate, references, trigger
  on table public.cloud_backup_manifests from authenticated;
revoke insert, update, delete, truncate, references, trigger
  on table public.cloud_backup_heads from authenticated;

grant select on table public.church_cloud_workspaces to authenticated;
grant select on table public.church_cloud_members to authenticated;
grant select on table public.cloud_backup_manifests to authenticated;
grant select on table public.cloud_backup_heads to authenticated;

revoke all on all sequences in schema public from anon, authenticated;

-- Les futures tables ne seront plus exposées à anon par défaut (les lectures
-- côté application restent explicites via les migrations de rôle).
alter default privileges in schema public revoke all on tables from anon;
alter default privileges in schema public revoke all on sequences from anon;

-- ---------------------------------------------------------------------------
-- Fonctions : exécution interdite à anon sauf la sonde de maintien d'activité
-- ---------------------------------------------------------------------------
revoke all on function public.is_church_backup_member(uuid) from public, anon;
revoke all on function public.can_write_church_backup(uuid) from public, anon;
revoke all on function public.create_church_backup_workspace(uuid, text, text) from public, anon;
revoke all on function public.create_church_backup_invite(uuid, text) from public, anon;
revoke all on function public.accept_church_backup_invite(uuid) from public, anon;
revoke all on function public.publish_church_backup(uuid, bigint, text, integer, bigint, text) from public, anon;
revoke all on function public.github_keepalive() from public;

grant execute on function public.is_church_backup_member(uuid) to authenticated;
grant execute on function public.can_write_church_backup(uuid) to authenticated;
grant execute on function public.create_church_backup_workspace(uuid, text, text) to authenticated;
grant execute on function public.create_church_backup_invite(uuid, text) to authenticated;
grant execute on function public.accept_church_backup_invite(uuid) to authenticated;
grant execute on function public.publish_church_backup(uuid, bigint, text, integer, bigint, text) to authenticated;
grant execute on function public.github_keepalive() to anon, authenticated;

-- ---------------------------------------------------------------------------
-- Index : clés étrangères et requêtes de maintenance
-- ---------------------------------------------------------------------------
create index if not exists church_cloud_workspaces_created_by_idx
  on public.church_cloud_workspaces (created_by);

create index if not exists church_cloud_invites_church_created_idx
  on public.church_cloud_invites (church_id, created_at desc);

create index if not exists church_cloud_invites_pending_idx
  on public.church_cloud_invites (expires_at)
  where redeemed_at is null;

create index if not exists cloud_backup_manifests_created_by_idx
  on public.cloud_backup_manifests (created_by);
