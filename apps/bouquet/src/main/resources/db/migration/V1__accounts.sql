-- アカウント（得意先、スタッフ、ログインの状態）の表です。
-- 長さの上限は shared の Limits と同じ値です。動かした SQL は書き換えず、直すときは新しい番号を足します。
create schema accounts;

create table accounts.staff_member (
  staff_id bigint generated always as identity,
  name varchar(100) not null,
  -- 前後の空白を除き、小文字にそろえた値
  email varchar(254) not null,
  -- Argon2id で作った、元に戻せない値
  password_hash varchar(255) not null,
  constraint staff_member_pkey primary key (staff_id),
  constraint staff_member_email_key unique (email),
  constraint staff_member_name_filled check (name ~ '[^[:space:]]'),
  constraint staff_member_email_normalized check (email <> '' and email = lower(email)),
  constraint staff_member_password_hash_filled check (password_hash <> '')
);

create table accounts.staff_role (
  staff_id bigint not null,
  role varchar(20) not null,
  constraint staff_role_pkey primary key (staff_id, role),
  constraint staff_role_staff_id_fkey foreign key (staff_id) references accounts.staff_member,
  -- フローリスト、仕入スタッフ、受注スタッフ
  constraint staff_role_role_known check (role in ('FLORIST', 'PURCHASER', 'ORDER_CLERK'))
);

create table accounts.customer (
  customer_id bigint generated always as identity,
  name varchar(100) not null,
  -- 前後の空白を除き、小文字にそろえた値
  email varchar(254) not null,
  phone varchar(20) not null,
  -- Argon2id で作った、元に戻せない値
  password_hash varchar(255) not null,
  constraint customer_pkey primary key (customer_id),
  constraint customer_email_key unique (email),
  constraint customer_name_filled check (name ~ '[^[:space:]]'),
  constraint customer_email_normalized check (email <> '' and email = lower(email)),
  constraint customer_phone_filled check (phone ~ '[^[:space:]]'),
  constraint customer_password_hash_filled check (password_hash <> '')
);

create table accounts.login_session (
  -- Cookie の番号を SHA-256 で変えた値（16 進の 64 文字）。元の番号は保存しない
  session_id varchar(64) not null,
  account_kind varchar(10) not null,
  -- account_kind が CUSTOMER なら得意先、STAFF ならスタッフの番号
  account_id bigint not null,
  last_activity_at timestamptz not null,
  constraint login_session_pkey primary key (session_id),
  constraint login_session_session_id_hashed check (session_id ~ '^[0-9a-f]{64}$'),
  constraint login_session_account_kind_known check (account_kind in ('CUSTOMER', 'STAFF'))
);
