/**
 * 得意先
 *
 * <p>得意先を識別し（得意先 ID を発行し）、注文で照合する Unit（ADR-0002。管理スライスはフェーズ 3）。
 * 認証は unit-account の契約を使う（ADR-0007）。
 */
@Application
package com.example.bouquet.customer;

import org.jmolecules.architecture.hexagonal.Application;
