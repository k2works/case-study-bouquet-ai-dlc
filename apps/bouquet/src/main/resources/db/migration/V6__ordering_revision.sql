-- 受注に、取り消しの記録と、重なりを断る決まりと、索引を足します。
-- 合わない受注があると、ここで止まり、何も変わりません。直し方は手順書の「表の変更が止まったとき」にあります。

-- 重なりの調べと、決まりを足す間は、ほかの保存を待たせる。読むことはできる
lock table ordering.customer_order in share row exclusive mode;

-- 同じ確定用の番号の受注があると、一意の決まりを足せない。決まりの名前と数だけを出して止める（番号の値は出さない）
do $$
declare
  repeated bigint;
  cancelled bigint;
begin
  select count(*) into repeated from (
    select 1 from ordering.customer_order group by submission_key having count(*) > 1
  ) groups;
  if repeated > 0 then
    raise exception 'V6 を止めました。重なった数：%', repeated
      using errcode = '23505', constraint = 'customer_order_submission_key_key';
  end if;

  -- 取り消しの 3 項目は、人が決めるので、付け替える操作では直さない
  select count(*) into cancelled from ordering.customer_order where status = 'CANCELLED';
  if cancelled > 0 then
    raise exception 'V6 を止めました。取消の受注の数：%', cancelled
      using errcode = '23514', constraint = 'customer_order_cancel_consistent';
  end if;
end
$$;

-- 取り消した日時、スタッフの番号、取り消した時点のスタッフの氏名の写し。スタッフが消えても残るので、外部キーにはしない
alter table ordering.customer_order add column cancelled_at timestamptz;
alter table ordering.customer_order add column cancelled_by_staff_id bigint;
alter table ordering.customer_order add column cancelled_by_name varchar(100);

-- 取消のときだけ、3 項目がそろう。受注済のときは、3 項目とも空
alter table ordering.customer_order add constraint customer_order_cancel_consistent check (
  (status = 'CANCELLED') = (cancelled_at is not null)
  and (cancelled_at is not null) = (cancelled_by_staff_id is not null)
  and (cancelled_at is not null) = (cancelled_by_name is not null));

-- 同じ確定用の番号の受注は 1 件だけ。発行の記録を消した後も、受注が持つ番号で確かめられる
alter table ordering.customer_order
  add constraint customer_order_submission_key_key unique (submission_key);

-- 一覧の並び（出荷日、注文番号）と、出荷日の絞り込み
create index customer_order_shipping_order_index
  on ordering.customer_order (shipping_date, order_number);
-- 届け日の絞り込み
create index customer_order_delivery_date_index on ordering.customer_order (delivery_date);
-- 出荷日の範囲で、取り消していない受注を読む
create index customer_order_shipping_status_index
  on ordering.customer_order (shipping_date, status);
-- 古い確定用の番号の記録を消す
create index order_submission_issued_at_index on ordering.order_submission (issued_at);
