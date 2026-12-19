-- ログインの失敗の記録と、スタッフが有効かどうかを足します。回数の上限は accounts の LoginRules と同じ値です。
create table accounts.login_failure (
  -- どちらのログインの画面で失敗したか
  account_kind varchar(10) not null,
  -- そろえたメールアドレスを、秘密の鍵を混ぜて HMAC-SHA-256 で変えた値（16 進の 64 文字）。元の文字は保存しない
  email_key varchar(64) not null,
  failed_count integer not null,
  last_failed_at timestamptz not null,
  -- 回数が 5 のときだけ持つ
  locked_until timestamptz,
  constraint login_failure_pkey primary key (account_kind, email_key),
  constraint login_failure_account_kind_known check (account_kind in ('CUSTOMER', 'STAFF')),
  constraint login_failure_email_key_hashed check (email_key ~ '^[0-9a-f]{64}$'),
  constraint login_failure_failed_count_range check (failed_count between 1 and 5),
  constraint login_failure_locked_by_count check ((failed_count = 5) = (locked_until is not null))
);

-- 今いるスタッフと、この項目を知らない前の版が登録するスタッフは、有効になる
alter table accounts.staff_member add column active boolean not null default true;

-- 古い記録を探して消すための索引
create index login_failure_last_failed_at_idx on accounts.login_failure (last_failed_at);
create index login_session_last_activity_at_idx on accounts.login_session (last_activity_at);
