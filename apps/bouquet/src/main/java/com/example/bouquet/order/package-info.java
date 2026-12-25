/**
 * 受注
 *
 * <p>注文を受け付け、受注を管理する Unit。注文は在庫の確保とともに原子的に受け付ける（足りなければ何も変えずに拒否する）。
 */
@Application
package com.example.bouquet.order;

import org.jmolecules.architecture.hexagonal.Application;
