package bouquet.staffweb;

import static java.util.stream.Collectors.toMap;
import static java.util.stream.Collectors.toSet;

import bouquet.accounts.Accounts;
import bouquet.accounts.DisplayName;
import bouquet.accounts.StaffChoice;
import bouquet.operationlog.EntrySearch;
import bouquet.operationlog.OperationEntry;
import bouquet.operationlog.OperationLog;
import bouquet.shared.Actor;
import bouquet.shared.BusinessCalendar;
import bouquet.shared.FieldErrors;
import bouquet.shared.JapaneseText;
import bouquet.shared.Page;
import bouquet.shared.Refusal;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Clock;
import java.time.DateTimeException;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.ModelAndView;

/** 操作の記録（S11、F21）。探して見るだけで、変える入口は作らない（BR12.2）。 */
@Controller
class OperationLogController {
  static final String PATH = "/operation-log";

  /** 担当者の選択肢のうち、この PC の命令を指す値。担当者 ID には使えない文字を含む。 */
  private static final String SYSTEM = "_system";

  private static final String SYSTEM_LABEL = "この PC の命令";
  private static final String UNKNOWN_KIND = "その他の操作";
  private static final int FIRST_DAYS = 7;
  private static final Pattern DATE = Pattern.compile("\\d{4}-\\d{2}-\\d{2}");
  private static final Map<String, String> TARGETS =
      Map.of("item", "単品", "product", "商品", "staff", "担当者");

  private final OperationLog operationLog;
  private final Accounts accounts;
  private final StaffWebRegistry registry;
  private final Clock clock;

  OperationLogController(
      OperationLog operationLog, Accounts accounts, StaffWebRegistry registry, Clock clock) {
    this.operationLog = operationLog;
    this.accounts = accounts;
    this.registry = registry;
    this.clock = clock;
  }

  /** 探す条件の文字。日付として読めない値も、直せるようにそのまま残す。 */
  public record Form(String from, String to, String staff, String kind) {
    /** 条件を持つ、画面の場所。 */
    public String path() {
      return PATH
          + "?from="
          + BasicInfoPages.encode(from)
          + "&to="
          + BasicInfoPages.encode(to)
          + "&staff="
          + BasicInfoPages.encode(staff)
          + "&kind="
          + BasicInfoPages.encode(kind);
    }
  }

  /** 選択肢の 1 つ。 */
  public record Choice(String value, String label) {}

  /**
   * 表の 1 行。
   *
   * @param personalContent 個人情報。なければ null
   */
  public record Row(
      String time,
      String staffName,
      String kind,
      String target,
      String content,
      @Nullable String personalContent,
      boolean isAnonymized) {}

  @Screen
  @GetMapping(PATH)
  ModelAndView search(
      @RequestParam(required = false) @Nullable String from,
      @RequestParam(required = false) @Nullable String to,
      @RequestParam(defaultValue = "") String staff,
      @RequestParam(defaultValue = "") String kind,
      @RequestParam(defaultValue = "1") String page,
      HttpServletRequest request) {
    // 記録の日時は本当の時刻なので、確認用に指定した日付は使わない（BR12.3）。
    var now = clock.instant();
    var today = LocalDate.ofInstant(now, BusinessCalendar.ZONE);
    var form =
        new Form(
            from == null ? today.minusDays(FIRST_DAYS - 1L).toString() : from,
            to == null ? today.toString() : to,
            staff,
            kind);
    var model = new HashMap<String, Object>();
    model.put("form", form);
    model.put("staffChoices", staffChoices(staff));
    model.put("kindChoices", kindChoices(kind));
    model.put("seenAt", JapaneseText.dateTime(now));

    var errors = new FieldErrors();
    var firstDay = readDate(errors, "from", form.from());
    var lastDay = readDate(errors, "to", form.to());
    if (firstDay != null && lastDay != null && firstDay.isAfter(lastDay)) {
      errors.add("from", "始めの日は、終わりの日と同じか、前の日にしてください。");
    }
    if (firstDay == null || lastDay == null || !errors.isEmpty()) {
      RequestFacts.refuse(request, Refusal.INVALID_INPUT);
      model.put("errors", new FormErrors(errors.toResult().refusal().fieldErrors()));
      model.put("page", null);
      return Pages.show("staff/operation-log", 422, model);
    }
    var found = find(firstDay, lastDay, form, BasicInfoPages.pageNumber(page));
    model.put("errors", FormErrors.NONE);
    model.put("page", found);
    model.put("rows", rowsOf(found.items(), now));
    return Pages.show("staff/operation-log", model);
  }

  private Page<OperationEntry> find(LocalDate from, LocalDate to, Form form, int pageNumber) {
    var isSystem = form.staff().equals(SYSTEM);
    var search =
        new EntrySearch(
            from,
            to,
            form.staff().isEmpty() || isSystem ? null : form.staff(),
            isSystem ? Actor.Kind.SYSTEM : null,
            form.kind().isEmpty() ? null : form.kind());
    var offset = Math.clamp((pageNumber - 1L) * Page.SIZE, 0, Integer.MAX_VALUE);
    return operationLog.searchEntries(search, offset, Page.SIZE);
  }

  /** 画面が送る形の日付だけを受ける。読めなければ誤りを足し、null を返す。 */
  private static @Nullable LocalDate readDate(FieldErrors errors, String field, String value) {
    if (DATE.matcher(value).matches()) {
      try {
        return LocalDate.parse(value);
      } catch (DateTimeException e) {
        // 2 月 30 日のような、ない日付。下で誤りとする。
      }
    }
    errors.add(field, "日付を入れてください。");
    return null;
  }

  // ---- 選択肢 ----

  private List<Choice> staffChoices(String chosen) {
    var choices = new ArrayList<Choice>();
    for (var staff : accounts.getStaffChoices()) {
      choices.add(new Choice(staff.staffId(), labelOf(staff)));
    }
    choices.add(new Choice(SYSTEM, SYSTEM_LABEL));
    return withChosen(choices, chosen, "登録のない担当者");
  }

  private static String labelOf(StaffChoice staff) {
    return staff.name() + "（" + staff.staffId() + "）" + (staff.isActive() ? "" : "（停止中）");
  }

  private List<Choice> kindChoices(String chosen) {
    var choices = new ArrayList<Choice>();
    for (var kind : registry.operationKinds()) {
      choices.add(new Choice(kind.kind(), kind.label()));
    }
    return withChosen(choices, chosen, UNKNOWN_KIND);
  }

  /** 選択肢にない値で探したときに、「すべて」を選んだように見せない。 */
  private static List<Choice> withChosen(List<Choice> choices, String chosen, String unknown) {
    if (!chosen.isEmpty() && choices.stream().noneMatch(one -> one.value().equals(chosen))) {
      choices.add(new Choice(chosen, unknown));
    }
    return choices;
  }

  // ---- 行 ----

  private List<Row> rowsOf(List<OperationEntry> entries, Instant now) {
    var staffIds =
        entries.stream().map(OperationEntry::staffId).filter(Objects::nonNull).collect(toSet());
    var names =
        accounts.getDisplayNames(staffIds).stream()
            .collect(toMap(DisplayName::staffId, DisplayName::name));
    return entries.stream()
        .map(entry ->
            new Row(
                timeOf(entry.occurredAt(), now),
                nameOf(entry.staffId(), names),
                kindOf(entry.operationKind()),
                targetOf(entry),
                entry.content(),
                entry.personalContent(),
                entry.isAnonymized()))
        .toList();
  }

  /** 年が違う記録には、年も示す。 */
  private static String timeOf(Instant time, Instant now) {
    var year = time.atZone(BusinessCalendar.ZONE).getYear();
    var isThisYear = year == now.atZone(BusinessCalendar.ZONE).getYear();
    return (isThisYear ? "" : year + "年") + JapaneseText.dateTime(time);
  }

  private static String nameOf(@Nullable String staffId, Map<String, String> names) {
    return staffId == null ? SYSTEM_LABEL : names.getOrDefault(staffId, staffId);
  }

  private String kindOf(String operationKind) {
    return registry.operationKinds().stream()
        .filter(one -> one.kind().equals(operationKind))
        .map(StaffWebRegistry.OperationKind::label)
        .findFirst()
        .orElse(UNKNOWN_KIND);
  }

  /** 「単品 BA001」のような対象。仕入先の番号は、人が読む値ではないため示さない。 */
  private static String targetOf(OperationEntry entry) {
    return switch (entry.targetKind()) {
      case "supplier" -> "仕入先";
      case "shop-contact" -> "店の連絡先";
      default -> {
        var label = TARGETS.get(entry.targetKind());
        yield label == null ? entry.targetId() : label + " " + entry.targetId();
      }
    };
  }
}
