-- 在庫（単品ごとの数えた在庫の記録、入荷日ごとの在庫の行、入荷予定）の表です。新しい表だけを足し、今ある表には触れません。
-- 今あるデータで止まる条件はありません。
-- 行 50 行と入荷予定 50 件の上限は、数えた日より前の古い入荷予定が数に入ってしまうので、表の決まりにはせず、shared の Limits と入力の検査で守ります。
create schema inventory;

-- 単品 1 つにつき、最後に数えた在庫の記録が 1 つ。保存の単位であり、版の番号の持ち主
create table inventory.item_stock (
  -- 単品の番号。スキーマをまたぐ外部キーは作らない決まりなので、単品があることは、保存の入口が確かめる（単品を消す操作はない）
  item_id bigint not null,
  counted_on date not null,
  -- 保存のたびに 1 増える。初めて保存するときは 1
  version integer not null,
  updated_at timestamptz not null,
  -- スタッフが消えても記録は残すので、外部キーにはしない
  updated_by_staff_id bigint not null,
  -- 保存したときのスタッフの氏名の写し
  updated_by_name varchar(100) not null,
  constraint item_stock_pkey primary key (item_id),
  constraint item_stock_version_range check (version >= 1),
  constraint item_stock_updated_by_name_filled check (updated_by_name ~ '[^[:space:]]')
);

-- 数えた日の朝に、入荷日ごとに残っていた数量。記録を消したら、行も消える
create table inventory.stock_lot (
  item_id bigint not null,
  arrived_on date not null,
  quantity integer not null,
  constraint stock_lot_pkey primary key (item_id, arrived_on),
  constraint stock_lot_item_id_fkey foreign key (item_id)
    references inventory.item_stock on delete cascade,
  constraint stock_lot_quantity_range check (quantity >= 0)
);

-- これから届く予定。同じ単品の同じ日に、複数の件を持てる。記録を消したら、件も消える
create table inventory.expected_arrival (
  arrival_id bigint generated always as identity,
  item_id bigint not null,
  arrives_on date not null,
  quantity integer not null,
  constraint expected_arrival_pkey primary key (arrival_id),
  constraint expected_arrival_item_id_fkey foreign key (item_id)
    references inventory.item_stock on delete cascade,
  constraint expected_arrival_quantity_range check (quantity >= 1)
);

-- 数えた日以降の件だけを、単品ごとに読む。古い件は索引で読み飛ばす
create index expected_arrival_item_arrives_index
  on inventory.expected_arrival (item_id, arrives_on);
