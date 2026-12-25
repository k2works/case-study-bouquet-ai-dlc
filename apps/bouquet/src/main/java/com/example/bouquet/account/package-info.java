/**
 * アカウントと認証
 *
 * <p>スタッフと得意先を、パスワードと OTP（TOTP）の二段階で認証する Unit（ADR-0007）。他の Unit に依存しない。
 */
@Application
package com.example.bouquet.account;

import org.jmolecules.architecture.hexagonal.Application;
