package com.bouquet.accounts.screen;

import com.bouquet.shared.SessionToken;

/**
 * ログインの結果です。
 *
 * @param token ブラウザーの Cookie に入れる番号
 */
public record LoginTicket(SessionToken token, OperatorView operator) {}
