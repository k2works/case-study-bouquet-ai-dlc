package com.bouquet.web;

import com.bouquet.shared.ViolatedConstraint;
import java.sql.SQLException;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.flywaydb.core.api.FlywayException;
import org.springframework.boot.diagnostics.AbstractFailureAnalyzer;
import org.springframework.boot.diagnostics.FailureAnalysis;

/**
 * 表の変更が失敗して始まらないときに、当たった決まりの名前と、手順書の見る所を出します（NFR10.12）。
 *
 * <p>例外の文章には商品の名前や SQL が入るので、出しません。
 */
class MigrationFailureAnalyzer extends AbstractFailureAnalyzer<FlywayException> {

  /** 手順書の見出しです。 */
  static final String RUNBOOK_HEADING = "表の変更が止まったとき";

  private static final Pattern COUNT = Pattern.compile("(重なった数|取消の受注の数)：([0-9]{1,18})");

  @Override
  protected FailureAnalysis analyze(Throwable rootFailure, FlywayException cause) {
    return new FailureAnalysis(
        "データベースの表の変更が止まりました。決まりの名前：%s、SQL State：%s%s"
            .formatted(
                ViolatedConstraint.nameIn(cause).orElse("なし"), stateIn(cause), countIn(cause)),
        "アプリケーション開発環境セットアップ手順書の「" + RUNBOOK_HEADING + "」を見てください。",
        cause);
  }

  /** 表の変更の案内に入れてある、合わないものの数です（V6 の「重なった数」と「取消の受注の数」）。数の部分だけを取り出し、ほかの文字は出しません。 */
  private static String countIn(Throwable failure) {
    for (Throwable cause = failure; cause != null; cause = cause.getCause()) {
      if (cause instanceof SQLException database && database.getMessage() != null) {
        Matcher count = COUNT.matcher(database.getMessage());
        if (count.find()) {
          return "、" + count.group(1) + "：" + count.group(2);
        }
      }
    }
    return "";
  }

  private static String stateIn(Throwable failure) {
    for (Throwable cause = failure; cause != null; cause = cause.getCause()) {
      if (cause instanceof SQLException database && database.getSQLState() != null) {
        return database.getSQLState();
      }
    }
    return "なし";
  }
}
