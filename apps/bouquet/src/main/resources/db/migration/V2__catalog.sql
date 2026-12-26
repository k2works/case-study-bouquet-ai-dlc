-- 商品（単品、花束と構成）の表です。長さと大きさの上限は shared の Limits と同じ値です。
create schema catalog;

create table catalog.item (
  item_id bigint generated always as identity,
  name varchar(100) not null,
  shelf_life_days integer not null,
  purchase_unit integer not null,
  lead_time_days integer not null,
  supplier_name varchar(100) not null,
  constraint item_pkey primary key (item_id),
  constraint item_name_filled check (name ~ '[^[:space:]]'),
  constraint item_shelf_life_days_range check (shelf_life_days between 1 and 365),
  constraint item_purchase_unit_range check (purchase_unit between 1 and 9999),
  constraint item_lead_time_days_range check (lead_time_days between 0 and 365),
  constraint item_supplier_name_filled check (supplier_name ~ '[^[:space:]]')
);

create table catalog.bouquet (
  bouquet_id bigint generated always as identity,
  name varchar(100) not null,
  -- 税込みの円
  price integer not null,
  sale_status varchar(10) not null,
  constraint bouquet_pkey primary key (bouquet_id),
  constraint bouquet_name_filled check (name ~ '[^[:space:]]'),
  constraint bouquet_price_range check (price between 1 and 9999999),
  -- 販売中、販売停止
  constraint bouquet_sale_status_known check (sale_status in ('ON_SALE', 'STOPPED'))
);

create table catalog.bouquet_component (
  bouquet_id bigint not null,
  -- 構成の行の順番。0 から始まる
  line_no integer not null,
  item_id bigint not null,
  quantity integer not null,
  constraint bouquet_component_pkey primary key (bouquet_id, line_no),
  constraint bouquet_component_bouquet_id_fkey foreign key (bouquet_id) references catalog.bouquet,
  constraint bouquet_component_item_id_fkey foreign key (item_id) references catalog.item,
  constraint bouquet_component_line_no_range check (line_no between 0 and 49),
  constraint bouquet_component_quantity_range check (quantity between 1 and 9999)
);
