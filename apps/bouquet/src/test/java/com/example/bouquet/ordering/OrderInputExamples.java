package com.example.bouquet.ordering;

import com.example.bouquet.ordering.application.OrderInput;
import com.example.bouquet.ordering.application.OrderInput.CustomerInput;
import com.example.bouquet.ordering.application.OrderInput.RecipientInput;
import com.example.bouquet.shared.FieldError;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/** 注文の入力の例の表（SD24、Q4）。画面の試験、StorefrontUI の試験、Ordering の試験が、この表を同じ組み立て方で読む。 */
public final class OrderInputExamples {

  /** 表の置き場所。1 つだけを正とする。 */
  public static final String RESOURCE = "/ordering/order-input-examples.json";

  /** CT4 の欄の順。 */
  public static final List<String> FIELDS =
      List.of(
          "deliveryDate",
          "recipient.name",
          "recipient.address",
          "recipient.phone",
          "message",
          "customer.name",
          "customer.phone",
          "customer.email");

  private OrderInputExamples() {}

  /**
   * 表の 1 行。
   *
   * @param id 行の名前
   * @param scope both か serverOnly
   * @param note 行の意味。serverOnly の行では、画面から送れない理由
   * @param values 8 つの欄の値。base に input を重ね、組み立てたもの。CT4 の欄の順
   * @param expected checkOrder の答えの、欄と誤りの種類の並び
   * @param messages 欄ごとの誤りの文。{period} は届け日の範囲の書き方
   */
  public record Row(
      String id,
      String scope,
      String note,
      Map<String, String> values,
      List<Expected> expected,
      Map<String, String> messages) {

    /** 画面でも試す行か。 */
    public boolean onScreen() {
      return "both".equals(scope);
    }

    /** Ordering に渡す入力。 */
    public OrderInput input(String bouquetId) {
      return new OrderInput(
          bouquetId,
          values.get("deliveryDate"),
          new RecipientInput(
              values.get("recipient.name"),
              values.get("recipient.address"),
              values.get("recipient.phone")),
          values.get("message"),
          new CustomerInput(
              values.get("customer.name"),
              values.get("customer.phone"),
              values.get("customer.email")));
    }

    @Override
    public String toString() {
      return id;
    }
  }

  /**
   * 欄と誤りの種類の組。
   *
   * @param field 欄の名前
   * @param kind CT4 の種類の名前（required、tooLong、badFormat、outOfRange）
   */
  public record Expected(String field, String kind) {

    /** 答えの誤りから作る。 */
    public static Expected of(FieldError error) {
      return new Expected(error.field(), kindName(error.kind()));
    }
  }

  /** 種類を、CT4 の名前（TOO_LONG なら tooLong）にする。 */
  public static String kindName(FieldError.Kind kind) {
    String[] words = kind.name().toLowerCase(Locale.ROOT).split("_");
    StringBuilder name = new StringBuilder(words[0]);
    for (int i = 1; i < words.length; i++) {
      name.append(Character.toUpperCase(words[i].charAt(0))).append(words[i].substring(1));
    }
    return name.toString();
  }

  /** 表を読む。届け日は today から数える。 */
  public static List<Row> load(LocalDate today) {
    JsonNode table = read();
    JsonNode base = table.get("base");
    List<Row> rows = new ArrayList<>();
    for (JsonNode row : table.get("rows")) {
      Map<String, String> values = new LinkedHashMap<>();
      for (String field : FIELDS) {
        JsonNode value =
            row.get("input").has(field) ? row.get("input").get(field) : base.get(field);
        values.put(field, build(value, today));
      }
      List<Expected> expected = new ArrayList<>();
      for (JsonNode error : row.get("expected")) {
        expected.add(new Expected(error.get("field").asString(), error.get("kind").asString()));
      }
      Map<String, String> messages = new LinkedHashMap<>();
      row.get("messages")
          .properties()
          .forEach(entry -> messages.put(entry.getKey(), entry.getValue().asString()));
      rows.add(
          new Row(
              row.get("id").asString(),
              row.get("scope").asString(),
              row.get("note").asString(),
              Map.copyOf(values),
              List.copyOf(expected),
              Map.copyOf(messages)));
    }
    return List.copyOf(rows);
  }

  private static JsonNode read() {
    try (InputStream in = OrderInputExamples.class.getResourceAsStream(RESOURCE)) {
      if (in == null) {
        throw new IllegalStateException("例の表がありません: " + RESOURCE);
      }
      return new ObjectMapper().readTree(in);
    } catch (IOException unreadable) {
      throw new UncheckedIOException(unreadable);
    }
  }

  /** 値を組み立てる。文字、部品の並び、届け日の { daysAhead } のどれか。 */
  private static String build(JsonNode value, LocalDate today) {
    if (value.isString()) {
      return value.asString();
    }
    if (value.has("daysAhead")) {
      return today.plusDays(value.get("daysAhead").asInt()).toString();
    }
    StringBuilder built = new StringBuilder();
    for (JsonNode part : value) {
      built.append(
          part.isString()
              ? part.asString()
              : part.get("repeat").asString().repeat(part.get("count").asInt()));
    }
    return built.toString();
  }
}
