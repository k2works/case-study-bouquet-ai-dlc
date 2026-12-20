-- 商品に更新の回数と、重なりを断る決まりを足します。
-- 合わない商品があると、ここで止まり、何も変わりません。直し方は手順書の「表の変更が止まったとき」にあります。

-- 今ある商品と、この項目を知らない前の版が登録する商品は、1 になる
alter table catalog.item add column revision integer not null default 1;
alter table catalog.item add constraint item_revision_range check (revision >= 1);
alter table catalog.bouquet add column revision integer not null default 1;
alter table catalog.bouquet add constraint bouquet_revision_range check (revision >= 1);

-- 名前の前後に空白がないこと。空白の文字は、shared の InputCheck が除くものと同じ
alter table catalog.item add constraint item_name_trimmed check (name = btrim(name,
  U&'\0009\000A\000B\000C\000D\001C\001D\001E\001F\0020\00A0\1680\2000\2001\2002\2003\2004\2005\2006\2007\2008\2009\200A\2028\2029\202F\205F\3000'));
alter table catalog.bouquet add constraint bouquet_name_trimmed check (name = btrim(name,
  U&'\0009\000A\000B\000C\000D\001C\001D\001E\001F\0020\00A0\1680\2000\2001\2002\2003\2004\2005\2006\2007\2008\2009\200A\2028\2029\202F\205F\3000'));

-- 同じ名前は 1 つだけ。花束は販売停止のものも含む
alter table catalog.item add constraint item_name_key unique (name);
alter table catalog.bouquet add constraint bouquet_name_key unique (name);

-- 1 つの花束の中で、同じ単品は 1 行だけ
alter table catalog.bouquet_component
  add constraint bouquet_component_item_key unique (bouquet_id, item_id);
