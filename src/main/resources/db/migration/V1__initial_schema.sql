create extension if not exists vector;

create table users (
    id uuid primary key,
    username varchar(80) not null unique,
    password_hash varchar(255) not null,
    role varchar(40) not null,
    enabled boolean not null default true,
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now()
);

create table memory_records (
    id uuid primary key,
    user_id uuid not null references users (id) on delete cascade,
    raw_text text not null,
    normalized_title varchar(180) not null,
    summary text not null,
    type varchar(40) not null,
    occurred_at timestamptz not null,
    source varchar(60) not null,
    embedding_status varchar(40) not null default 'pending',
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now(),
    constraint memory_records_type_check check (
        type in ('task','idea','learning','interview','project','life','review','other')
    ),
    constraint memory_records_embedding_status_check check (
        embedding_status in ('pending','completed','retryable_failed','failed','disabled')
    ),
    constraint memory_records_id_user_id_unique unique (id, user_id)
);

create table memory_tags (
    id uuid primary key,
    user_id uuid not null references users (id) on delete cascade,
    name varchar(80) not null,
    normalized_name varchar(80) not null,
    created_at timestamptz not null default now(),
    constraint memory_tags_user_normalized_name_unique unique (user_id, normalized_name),
    constraint memory_tags_id_user_id_unique unique (id, user_id)
);

create table memory_record_tags (
    memory_record_id uuid not null references memory_records (id) on delete cascade,
    tag_id uuid not null references memory_tags (id) on delete cascade,
    primary key (memory_record_id, tag_id)
);

create function enforce_memory_record_tag_owner()
returns trigger
language plpgsql
as $$
begin
    if not exists (
        select 1
        from memory_records mr
        join memory_tags mt on mt.id = new.tag_id
        where mr.id = new.memory_record_id
          and mr.user_id = mt.user_id
    ) then
        raise exception 'memory record and tag must belong to the same user';
    end if;

    return new;
end;
$$;

create trigger memory_record_tags_owner_check
before insert or update on memory_record_tags
for each row
execute function enforce_memory_record_tag_owner();

create table extracted_actions (
    id uuid primary key,
    user_id uuid not null references users (id) on delete cascade,
    memory_record_id uuid not null,
    title varchar(180) not null,
    due_at timestamptz,
    reminder_intent boolean not null default false,
    status varchar(40) not null default 'open',
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now(),
    constraint extracted_actions_memory_record_owner_fkey
        foreign key (memory_record_id, user_id) references memory_records (id, user_id) on delete cascade,
    constraint extracted_actions_status_check check (status in ('open','done','dismissed'))
);

create table memory_embeddings (
    memory_record_id uuid primary key,
    user_id uuid not null references users (id) on delete cascade,
    embedding vector(1536) not null,
    model varchar(120) not null,
    generated_at timestamptz not null default now(),
    constraint memory_embeddings_memory_record_owner_fkey
        foreign key (memory_record_id, user_id) references memory_records (id, user_id) on delete cascade
);

create table skills (
    id uuid primary key,
    name varchar(120) not null unique,
    description text not null,
    enabled boolean not null default true,
    config_json jsonb not null default '{}'::jsonb,
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now()
);

create table skill_invocations (
    id uuid primary key,
    user_id uuid references users (id) on delete set null,
    skill_name varchar(120) not null,
    input_json jsonb not null,
    output_json jsonb,
    success boolean not null,
    error_code varchar(80),
    error_message text,
    created_at timestamptz not null default now()
);

create table mcp_servers (
    id uuid primary key,
    name varchar(120) not null unique,
    endpoint varchar(500) not null,
    enabled boolean not null default true,
    config_json jsonb not null default '{}'::jsonb,
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now()
);

create table mcp_tool_invocations (
    id uuid primary key,
    user_id uuid references users (id) on delete set null,
    tool_name varchar(160) not null,
    input_json jsonb not null,
    output_json jsonb,
    success boolean not null,
    error_code varchar(80),
    error_message text,
    created_at timestamptz not null default now()
);

create index memory_records_user_occurred_idx on memory_records (user_id, occurred_at desc);
create index memory_records_user_type_idx on memory_records (user_id, type);
create index memory_record_tags_tag_idx on memory_record_tags (tag_id);
create index extracted_actions_user_due_idx on extracted_actions (user_id, due_at);
create index extracted_actions_user_status_idx on extracted_actions (user_id, status);
create index memory_embeddings_user_idx on memory_embeddings (user_id);
create index skill_invocations_name_created_idx on skill_invocations (skill_name, created_at desc);
create index mcp_tool_invocations_tool_created_idx on mcp_tool_invocations (tool_name, created_at desc);
