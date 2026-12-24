package com.bouquet.projection;

import static org.assertj.core.api.Assertions.assertThat;

import com.bouquet.projection.screen.ItemChoice;
import com.bouquet.projection.screen.ProjectionPage;
import com.bouquet.projection.screen.ProjectionPage.PageState;
import com.bouquet.projection.screen.ProjectionScreen;
import com.bouquet.projection.screen.ProjectionView;
import com.bouquet.shared.Result;
import com.bouquet.shared.Role;
import com.bouquet.shared.SessionToken;
import com.bouquet.testing.DatabaseTest;
import com.bouquet.testing.HttpBrowser;
import com.bouquet.testing.TestAccounts;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;

/** 同じ日に不足と廃棄の両方があるときの見せ方を確かめます（BR28.9）。計算は、不足の日に廃棄を出さないので、画面の部品に値を直接渡します。 */
@Tag("u6")
@Import(ProjectionBothMarksTest.Fixed.class)
class ProjectionBothMarksTest extends DatabaseTest {

  @Autowired private TestAccounts accounts;

  /** 決まった内容を返す、画面用の入口です。 */
  @TestConfiguration(proxyBeanMethods = false)
  static class Fixed {

    @Bean
    @Primary
    ProjectionScreen fixedProjection() {
      return (token, itemId) -> Result.ok(page());
    }

    private static ProjectionPage page() {
      LocalDate day = LocalDate.parse("2026-12-24");
      ProjectionView view =
          new ProjectionView(
              1,
              "赤バラ",
              10,
              2,
              LocalDate.parse("2026-12-23"),
              LocalDate.parse("2026-12-21"),
              false,
              30,
              List.of(
                  new ProjectionView.Day(LocalDate.parse("2026-12-23"), 0, 0, 0, 5, 0),
                  new ProjectionView.Day(day, 0, 20, 3, -6, 6)),
              List.of(day),
              List.of(day));
      return new ProjectionPage(
          List.of(new ItemChoice(1, "赤バラ", true)), PageState.NORMAL, view, true);
    }
  }

  @Test
  void 同じ日に両方あるときは_行は赤にし_文章は両方出す() {
    SessionToken token = accounts.loggedInStaff(Role.PURCHASER);

    String body = new HttpBrowser(port).withSession(token).get("/staff/projection").body();

    assertThat(body)
        .containsPattern("<tr[^>]*class=\"[^\"]*short[^\"]*\"")
        .contains("不足：6 本足りません")
        .contains("廃棄：3 本")
        .contains("−6");
    assertThat(body).doesNotContainPattern("<tr[^>]*class=\"[^\"]*waste");
  }
}
