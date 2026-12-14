create table public.scores (
    id bigint generated always as identity primary key,
    name text not null check (name ~ '^[A-Za-z0-9_-]{1,12}$'),
    score integer not null check (score between 1 and 2000),
    created_at timestamptz not null default now()
);

create index scores_rank_idx on public.scores (score desc, created_at asc);

alter table public.scores enable row level security;

grant select, insert on public.scores to anon;

create policy "anyone can read scores"
    on public.scores for select
    to anon
    using (true);

create policy "anyone can add a score"
    on public.scores for insert
    to anon
    with check (true);
