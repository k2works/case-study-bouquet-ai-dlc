/**
 * 届け日の変更
 *
 * <p>得意先の届け日の変更の申込と、受注スタッフの判断（確定・不可）を管理する Unit。確定は、在庫の確保の移動と
 * 受注の届け日の更新と申込の確定を、同じトランザクションで行う（ADR-0010）。
 */
@Application
package com.example.bouquet.datechange;

import org.jmolecules.architecture.hexagonal.Application;
