-- 受注（確定用の番号、受注と構成）の表です。長さと大きさの上限は shared の Limits と同じ値です。
-- 得意先、花束、単品の番号は、ほかのスキーマを指しますが、外部キーにはしません。
create schema ordering;

-- 注文番号。受け付けた順に増え、使った番号は使い直さない
create sequence ordering.order_number_seq as bigint start with 1;

create table ordering.order_submission (
  submission_key varchar(64) not null,
  operator_kind varchar(10) not null,
  -- operator_kind が CUSTOMER なら得意先、STAFF ならスタッフの番号
  operator_id bigint not null,
  issued_at timestamptz not null,
  constraint order_submission_pkey primary key (submission_key),
  constraint order_submission_submission_key_filled check (submission_key <> ''),
  constraint order_submission_operator_kind_known check (operator_kind in ('CUSTOMER', 'STAFF'))
);

create table ordering.customer_order (
  order_number bigint not null,
  channel varchar(10) not null,
  status varchar(10) not null,
  received_at timestamptz not null,
  -- 発行の記録を消した後も残すので、外部キーにしない。重なりなしの決まりは U4 で付ける
  submission_key varchar(64) not null,
  customer_id bigint,
  -- ここから price までは、注文したときの内容の写し
  orderer_name varchar(100) not null,
  orderer_phone varchar(20) not null,
  bouquet_id bigint not null,
  bouquet_name varchar(100) not null,
  price integer not null,
  delivery_date date not null,
  shipping_date date not null,
  recipient_name varchar(100) not null,
  recipient_address varchar(200) not null,
  recipient_phone varchar(20) not null,
  message varchar(1000),
  constraint customer_order_pkey primary key (order_number),
  constraint customer_order_order_number_positive check (order_number >= 1),
  constraint customer_order_channel_known check (channel in ('WEB', 'PHONE')),
  -- 受注済、取消
  constraint customer_order_status_known check (status in ('ACCEPTED', 'CANCELLED')),
  constraint customer_order_customer_by_channel check ((channel = 'WEB') = (customer_id is not null)),
  constraint customer_order_orderer_name_filled check (orderer_name ~ '[^[:space:]]'),
  constraint customer_order_orderer_phone_filled check (orderer_phone ~ '[^[:space:]]'),
  constraint customer_order_bouquet_name_filled check (bouquet_name ~ '[^[:space:]]'),
  constraint customer_order_price_range check (price between 1 and 9999999),
  constraint customer_order_shipping_day_before check (shipping_date = delivery_date - 1),
  constraint customer_order_recipient_name_filled check (recipient_name ~ '[^[:space:]]'),
  constraint customer_order_recipient_address_filled check (recipient_address ~ '[^[:space:]]'),
  constraint customer_order_recipient_phone_filled check (recipient_phone ~ '[^[:space:]]'),
  constraint customer_order_message_filled check (message ~ '[^[:space:]]')
);

create table ordering.customer_order_component (
  order_number bigint not null,
  -- 構成の行の順番。0 から始まる
  line_no integer not null,
  item_id bigint not null,
  item_name varchar(100) not null,
  quantity integer not null,
  constraint customer_order_component_pkey primary key (order_number, line_no),
  constraint customer_order_component_order_number_fkey
    foreign key (order_number) references ordering.customer_order,
  constraint customer_order_component_line_no_range check (line_no between 0 and 49),
  constraint customer_order_component_item_name_filled check (item_name ~ '[^[:space:]]'),
  constraint customer_order_component_quantity_range check (quantity between 1 and 9999)
);
