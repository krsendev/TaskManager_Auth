do $$
declare
    v_admin_id uuid;
    v_user_id uuid;
    v_cat_id bigint;
    v_task_id bigint;
begin
    select id into v_admin_id from auth.users where lower(email) = 'admin@example.com' limit 1;
    if v_admin_id is null then
        raise notice 'Akun admin@example.com belum ada di auth.users. Register dulu lewat aplikasi, POST /auth/register, atau jalankan cd backend && npm run seed.';
    else
        insert into public.profiles (id, email, display_name, role, created_at)
        values (v_admin_id, 'admin@example.com', 'Admin Demo', 'admin', (extract(epoch from now()) * 1000)::bigint)
        on conflict (id) do update
        set display_name = excluded.display_name,
            role = 'admin';

        select id into v_cat_id from public.categories
        where user_id = v_admin_id and name = 'Manajemen' limit 1;
        if v_cat_id is null then
            insert into public.categories (user_id, name)
            values (v_admin_id, 'Manajemen')
            returning id into v_cat_id;
        end if;

        select id into v_task_id from public.tasks
        where user_id = v_admin_id and name = 'Review data pengguna' limit 1;
        if v_task_id is null then
            insert into public.tasks (user_id, category_id, name, description, completed, created_at)
            values (
                v_admin_id,
                v_cat_id,
                'Review data pengguna',
                'Pantau statistik user dan tugas di panel admin',
                false,
                (extract(epoch from now()) * 1000)::bigint
            )
            returning id into v_task_id;
        end if;

        insert into public.subtasks (task_id, title, completed)
        select v_task_id, 'Cek statistik panel admin', false
        where not exists (
            select 1 from public.subtasks where task_id = v_task_id and title = 'Cek statistik panel admin'
        );

        insert into public.subtasks (task_id, title, completed)
        select v_task_id, 'Verifikasi role akun', true
        where not exists (
            select 1 from public.subtasks where task_id = v_task_id and title = 'Verifikasi role akun'
        );
    end if;

    select id into v_user_id from auth.users where lower(email) = 'user@example.com' limit 1;
    if v_user_id is null then
        raise notice 'Akun user@example.com belum ada di auth.users. Register dulu lewat aplikasi, POST /auth/register, atau jalankan cd backend && npm run seed.';
    else
        insert into public.profiles (id, email, display_name, role, created_at)
        values (v_user_id, 'user@example.com', 'User Demo', 'user', (extract(epoch from now()) * 1000)::bigint)
        on conflict (id) do update
        set display_name = excluded.display_name,
            role = 'user';

        select id into v_cat_id from public.categories
        where user_id = v_user_id and name = 'Kuliah' limit 1;
        if v_cat_id is null then
            insert into public.categories (user_id, name)
            values (v_user_id, 'Kuliah')
            returning id into v_cat_id;
        end if;

        select id into v_task_id from public.tasks
        where user_id = v_user_id and name = 'Kerjakan tugas Mobile Security' limit 1;
        if v_task_id is null then
            insert into public.tasks (user_id, category_id, name, description, completed, created_at)
            values (
                v_user_id,
                v_cat_id,
                'Kerjakan tugas Mobile Security',
                'Implementasi auth dan authorization',
                false,
                (extract(epoch from now()) * 1000)::bigint
            )
            returning id into v_task_id;
        end if;

        insert into public.subtasks (task_id, title, completed)
        select v_task_id, 'Uji login dan register', true
        where not exists (
            select 1 from public.subtasks where task_id = v_task_id and title = 'Uji login dan register'
        );

        insert into public.subtasks (task_id, title, completed)
        select v_task_id, 'Uji isolasi data antar akun', false
        where not exists (
            select 1 from public.subtasks where task_id = v_task_id and title = 'Uji isolasi data antar akun'
        );

        select id into v_cat_id from public.categories
        where user_id = v_user_id and name = 'Pribadi' limit 1;
        if v_cat_id is null then
            insert into public.categories (user_id, name)
            values (v_user_id, 'Pribadi')
            returning id into v_cat_id;
        end if;

        if not exists (
            select 1 from public.tasks where user_id = v_user_id and name = 'Beli kebutuhan mingguan'
        ) then
            insert into public.tasks (user_id, category_id, name, description, completed, created_at)
            values (
                v_user_id,
                v_cat_id,
                'Beli kebutuhan mingguan',
                'Daftar belanja rutin',
                true,
                (extract(epoch from now()) * 1000)::bigint
            );
        end if;
    end if;
end $$;
