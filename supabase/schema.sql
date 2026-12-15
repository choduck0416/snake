create extension if not exists pgcrypto with schema extensions;

create table if not exists public.players (
    id bigint generated always as identity primary key,
    name text not null check (name ~ '^[A-Za-z0-9_-]{2,12}$'),
    pass_hash text not null,
    created_at timestamptz not null default now()
);

create unique index if not exists players_name_key on public.players (lower(name));

create table if not exists public.sessions (
    token text primary key,
    player_id bigint not null references public.players (id) on delete cascade,
    expires_at timestamptz not null default now() + interval '30 days'
);

create table if not exists public.runs (
    id bigint generated always as identity primary key,
    player_id bigint not null references public.players (id) on delete cascade,
    mode text not null check (mode in ('classic', 'nowall', 'speed', 'maze')),
    score integer not null check (score between 1 and 2000),
    created_at timestamptz not null default now()
);

create index if not exists runs_rank_idx on public.runs (mode, score desc, created_at asc);

alter table public.players enable row level security;
alter table public.sessions enable row level security;
alter table public.runs enable row level security;

revoke all on public.players, public.sessions, public.runs from anon, authenticated;

create or replace function public.new_session(p_player bigint)
returns text
language plpgsql
security definer
set search_path = public, extensions
as $$
declare
    tok text := encode(gen_random_bytes(24), 'hex');
begin
    delete from sessions where player_id = p_player and expires_at < now();
    insert into sessions (token, player_id) values (tok, p_player);
    return tok;
end;
$$;

revoke all on function public.new_session(bigint) from public, anon, authenticated;

create or replace function public.sign_up(p_name text, p_pass text)
returns text
language plpgsql
security definer
set search_path = public, extensions
as $$
declare
    pid bigint;
begin
    if p_name is null or p_name !~ '^[A-Za-z0-9_-]{2,12}$' then
        raise exception 'BAD_NAME';
    end if;
    if p_pass is null or length(p_pass) not between 4 and 32 then
        raise exception 'BAD_PASS';
    end if;
    if exists (select 1 from players where lower(name) = lower(p_name)) then
        raise exception 'NAME_TAKEN';
    end if;
    insert into players (name, pass_hash)
    values (p_name, crypt(p_pass, gen_salt('bf')))
    returning id into pid;
    return new_session(pid);
end;
$$;

create or replace function public.sign_in(p_name text, p_pass text)
returns text
language plpgsql
security definer
set search_path = public, extensions
as $$
declare
    pid bigint;
    hash text;
begin
    select id, pass_hash into pid, hash from players where lower(name) = lower(p_name);
    if pid is null or crypt(p_pass, hash) <> hash then
        perform pg_sleep(0.5);
        raise exception 'BAD_LOGIN';
    end if;
    return new_session(pid);
end;
$$;

create or replace function public.sign_out(p_token text)
returns void
language sql
security definer
set search_path = public
as $$
    delete from sessions where token = p_token;
$$;

create or replace function public.whoami(p_token text)
returns text
language sql
stable
security definer
set search_path = public
as $$
    select p.name
    from sessions s
    join players p on p.id = s.player_id
    where s.token = p_token and s.expires_at > now();
$$;

create or replace function public.submit_run(p_token text, p_mode text, p_score integer)
returns void
language plpgsql
security definer
set search_path = public
as $$
declare
    pid bigint;
begin
    select player_id into pid from sessions where token = p_token and expires_at > now();
    if pid is null then
        raise exception 'NO_SESSION';
    end if;
    insert into runs (player_id, mode, score) values (pid, p_mode, p_score);
end;
$$;

create or replace function public.leaderboard(p_mode text, p_limit integer default 10)
returns table (name text, score integer)
language sql
stable
security definer
set search_path = public
as $$
    select p.name, max(r.score)::integer as score
    from runs r
    join players p on p.id = r.player_id
    where r.mode = p_mode
    group by p.id, p.name
    order by max(r.score) desc, min(r.created_at) asc
    limit least(greatest(p_limit, 1), 50);
$$;

grant execute on function public.sign_up(text, text) to anon;
grant execute on function public.sign_in(text, text) to anon;
grant execute on function public.sign_out(text) to anon;
grant execute on function public.whoami(text) to anon;
grant execute on function public.submit_run(text, text, integer) to anon;
grant execute on function public.leaderboard(text, integer) to anon;

create or replace function public.delete_account(p_token text, p_pass text)
returns void
language plpgsql
security definer
set search_path = public, extensions
as $$
declare
    pid bigint;
    hash text;
begin
    select p.id, p.pass_hash into pid, hash
    from sessions s
    join players p on p.id = s.player_id
    where s.token = p_token and s.expires_at > now();
    if pid is null then
        raise exception 'NO_SESSION';
    end if;
    if crypt(p_pass, hash) <> hash then
        perform pg_sleep(0.5);
        raise exception 'BAD_LOGIN';
    end if;
    delete from players where id = pid;
end;
$$;

grant execute on function public.delete_account(text, text) to anon;

notify pgrst, 'reload schema';
