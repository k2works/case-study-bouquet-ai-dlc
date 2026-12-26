/**
 * 出荷
 *
 * <p>当日の出荷対象と必要な花材の確認、出荷の登録を管理する Unit。出荷の登録は、受注を出荷済にし、在庫を消し込み、
 * 出荷の実績を残すことを、同じトランザクションで行う。
 */
@Application
package com.example.bouquet.shipping;

import org.jmolecules.architecture.hexagonal.Application;
