create extension if not exists vector;

create table users (
    id bigint generated always as identity primary key,
    username varchar(100) not null unique,
    display_name varchar(200),
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now()
);

create table memory_records (
    id bigint generated always as identity primary key,
    user_id bigint not null references users (id) on delete cascade,
    type varchar(32) not null,
    title varchar(500) not null,
    content text not null,
    source varchar(200),
    occurred_at timestamptz not null default now(),
    embedding_status varchar(32) not null default 'pending',
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now(),
    constraint memory_records_type_check check (
        type in ('task','idea','learning','interview','project','life','review','other')
    ),
    constraint memory_records_embedding_status_check check (
        embedding_status in ('pending','completed','retryable_failed','failed','disabled')
    )
);

create table memory_tags (
    id bigint generated always as identity primary key,
    user_id bigint not null references users (id) on delete cascade,
    name varchar(100) not null,
    normalized_name varchar(100) not null,
    created_at timestamptz not null default now(),
    constraint memory_tags_user_normalized_name_unique unique (user_id, normalized_name)
);

create table memory_record_tags (
    id bigint generated always as identity primary key,
    user_id bigint not null references users (id) on delete cascade,
    memory_record_id bigint not null references memory_records (id) on delete cascade,
    memory_tag_id bigint not null references memory_tags (id) on delete cascade,
    created_at timestamptz not null default now(),
    constraint memory_record_tags_record_tag_unique unique (memory_record_id, memory_tag_id)
);

create table extracted_actions (
    id bigint generated always as identity primary key,
    user_id bigint not null references users (id) on delete cascade,
    memory_record_id bigint references memory_records (id) on delete set null,
    title varchar(500) not null,
    status varchar(32) not null default 'open',
    due_at timestamptz,
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now(),
    constraint extracted_actions_status_check check (status in ('open','done','dismissed'))
);

create table memory_embeddings (
    id bigint generated always as identity primary key,
    user_id bigint not null references users (id) on delete cascade,
    memory_record_id bigint not null references memory_records (id) on delete cascade,
    embedding vector(1536) not null,
    created_at timestamptz not null default now(),
    constraint memory_embeddings_memory_record_unique unique (memory_record_id)
);

create table skills (
    id bigint generated always as identity primary key,
    user_id bigint not null references users (id) on delete cascade,
    name varchar(200) not null,
    description text,
    enabled boolean not null default true,
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now(),
    constraint skills_user_name_unique unique (user_id, name)
);

create table skill_invocations (
    id bigint generated always as identity primary key,
    user_id bigint not null references users (id) on delete cascade,
    skill_id bigint references skills (id) on delete set null,
    skill_name varchar(200) not null,
    input jsonb,
    output jsonb,
    created_at timestamptz not null default now()
);

create table mcp_servers (
    id bigint generated always as identity primary key,
    user_id bigint not null references users (id) on delete cascade,
    name varchar(200) not null,
    url text not null,
    enabled boolean not null default true,
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now(),
    constraint mcp_servers_user_name_unique unique (user_id, name)
);

create table mcp_tool_invocations (
    id bigint generated always as identity primary key,
    user_id bigint not null references users (id) on delete cascade,
    mcp_server_id bigint references mcp_servers (id) on delete set null,
    tool_name varchar(200) not null,
    request jsonb,
    response jsonb,
    created_at timestamptz not null default now()
);

create index memory_records_user_occurred_idx on memory_records (user_id, occurred_at desc);
create index memory_records_user_type_idx on memory_records (user_id, type);
create index memory_record_tags_tag_idx on memory_record_tags (memory_tag_id);
create index extracted_actions_user_due_idx on extracted_actions (user_id, due_at);
create index extracted_actions_user_status_idx on extracted_actions (user_id, status);
create index memory_embeddings_user_idx on memory_embeddings (user_id);
create index skill_invocations_name_created_idx on skill_invocations (skill_name, created_at desc);
create index mcp_tool_invocations_tool_created_idx on mcp_tool_invocations (tool_name, created_at desc);
