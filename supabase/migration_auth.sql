create table if not exists public.profiles (
    id uuid primary key references auth.users(id) on delete cascade,
    email text not null unique,
    display_name text not null default '',
    role text not null default 'user' check (role in ('user', 'admin')),
    created_at bigint not null default (extract(epoch from now()) * 1000)::bigint
);

alter table public.categories
    add column if not exists user_id uuid references auth.users(id) on delete cascade;

alter table public.tasks
    add column if not exists user_id uuid references auth.users(id) on delete cascade;

alter table public.categories drop constraint if exists categories_name_key;
create unique index if not exists idx_categories_user_name on public.categories(user_id, name);
create index if not exists idx_categories_user_id on public.categories(user_id);
create index if not exists idx_tasks_user_id on public.tasks(user_id);

alter table public.profiles enable row level security;

-- update public.profiles set role = 'admin' where email = 'admin@example.com';
