package com.example.bouquet.account.domain.model.account;

import com.example.bouquet.account.domain.model.DomainViolation;
import org.jmolecules.ddd.annotation.ValueObject;

import java.util.regex.Pattern;

/** ログイン ID。3〜100 文字の英数字と . _ @ - に限る。 */
@ValueObject
public record LoginId(String value) {

    private static final Pattern ALLOWED = Pattern.compile("[A-Za-z0-9._@-]{3,100}");

    public LoginId {
        if (value == null || !ALLOWED.matcher(value).matches()) {
            throw new DomainViolation("loginId", "ログイン ID は 3〜100 文字の英数字と . _ @ - で入力してください");
        }
    }
}
