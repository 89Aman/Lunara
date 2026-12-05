-- Audit existing Storage policies for overly broad reads on storage.objects.
-- Expected result: zero rows outside strictly owner-scoped tracker_export_read.
select
  schemaname,
  tablename,
  policyname,
  permissive,
  roles,
  cmd,
  qual,
  with_check
from pg_policies
where schemaname = 'storage'
  and tablename = 'objects'
  and (
    'public' = any(roles)
    or 'anon' = any(roles)
    or qual is null
    or qual ilike '%true%'
    or (qual ilike '%tracker-exports%' and policyname <> 'tracker_export_read')
  )
order by policyname;
