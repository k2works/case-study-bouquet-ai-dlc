package com.bouquet.staffconsole;

import static org.assertj.core.api.Assertions.assertThat;

import com.bouquet.projection.ProjectionScenes;
import com.bouquet.projection.screen.ProjectionPage;
import com.bouquet.projection.screen.ProjectionScreen;
import com.bouquet.shared.Result;
import com.bouquet.shared.Role;
import com.bouquet.shared.SessionToken;
import com.bouquet.staffconsole.StockChart.Bar;
import com.bouquet.testing.DatabaseTest;
import com.bouquet.testing.HttpBrowser;
import com.bouquet.testing.TestAccounts;
import com.bouquet.testing.TestShop;
import java.util.Locale;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.web.servlet.DispatcherServlet;
import org.springframework.web.servlet.ModelAndView;
import org.springframework.web.servlet.View;
import org.thymeleaf.spring6.view.ThymeleafViewResolver;

/**
 * 在庫推移（S-07）の画面の部品が、グラフ用の値をモデルに足す条件と、作れなかったときの動きを確かめます（BR39.1、BR39.2、BR39.6、NFR8.71、NFR10.24）。
 *
 * <p>グラフ用の値を作る部分は、コンストラクターで差し替えて、例外を投げさせます（BrokenInsert は表への追加を壊すだけで、ここには効きません）。
 */
@Tag("u9")
@ExtendWith(OutputCaptureExtension.class)
class ProjectionChartTest extends DatabaseTest {

  private static final String SECRET = "秘密の中身";

  @Autowired private StaffPages pages;
  @Autowired private ProjectionScreen screen;
  @Autowired private ProjectionController controller;
  @Autowired private TestAccounts accounts;
  @Autowired private TestShop shop;
  @Autowired private WebApplicationContext context;
  @Autowired private ThymeleafViewResolver resolver;

  private SessionToken purchaser;
  private long item;

  @BeforeEach
  void 仕入スタッフを用意し_開いている画面の呼び出しを作る() {
    purchaser = accounts.loggedInStaff(Role.PURCHASER);
    item = shop.item("赤バラ");
    // 部品を直接呼ぶので、画面の戻り先を作るための呼び出しを、代わりに用意する
    RequestContextHolder.setRequestAttributes(
        new ServletRequestAttributes(new MockHttpServletRequest("GET", "/staff/projection")));
  }

  @AfterEach
  void 呼び出しを戻す() {
    RequestContextHolder.resetRequestAttributes();
  }

  private void count() {
    ProjectionScenes.stock(jdbc, item, "2026-12-21");
    ProjectionScenes.lot(jdbc, item, "2026-12-19", 30);
    ProjectionScenes.order(jdbc, item, "2026-12-23", 40, false);
  }

  @Test
  void 状態が_NORMAL_のとき_表と同じ_14_日分の値から作ったグラフ用の値がモデルに入る() {
    count();

    ModelAndView page = controller.open(purchaser, null);

    ProjectionPage shown = (ProjectionPage) page.getModel().get("page");
    StockChart chart = (StockChart) page.getModel().get("chart");
    assertThat(chart).isNotNull();
    assertThat(chart).isEqualTo(StockChart.of(shown.view().days()));
    assertThat(chart.bars()).hasSize(14);
    assertThat(chart.bars())
        .extracting(Bar::negative)
        .containsExactlyElementsOf(shown.view().days().stream().map(d -> d.balance() < 0).toList());
  }

  @Test
  void 単品がないときは_グラフ用の値が入らない_BR39_2() {
    jdbc.update("truncate catalog.item restart identity cascade");

    ModelAndView page = controller.open(purchaser, null);

    assertThat(page.getModel()).containsKey("page").doesNotContainKey("chart");
  }

  @Test
  void 一度も数えていない単品は_グラフ用の値が入らない_BR39_2() {
    ModelAndView page = controller.open(purchaser, String.valueOf(item));

    assertThat(page.getModel()).containsKey("page").doesNotContainKey("chart");
  }

  @Test
  void 読み取りに失敗したときは_表もグラフも出さず_失敗の画面になる() {
    ProjectionScreen failing = (token, itemId) -> Result.<ProjectionPage>failed();
    ProjectionController broken =
        new ProjectionController(pages, failing, days -> StockChart.of(days));

    ModelAndView page = broken.open(purchaser, null);

    assertThat(page.getStatus()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
    assertThat(page.getModel()).doesNotContainKeys("page", "chart");
  }

  @Test
  void グラフ用の値を作る部分が例外を投げたら_グラフだけを出さず_表は出し_想定外のエラーを_1_行だけ記録する(CapturedOutput output) {
    count();
    ProjectionController broken =
        new ProjectionController(
            pages,
            screen,
            days -> {
              throw new IllegalStateException(SECRET + days.getFirst().date() + "赤バラ");
            });

    ModelAndView page = broken.open(purchaser, null);

    assertThat(page.getStatus()).isNull();
    assertThat(page.getViewName()).isEqualTo("staff/projection");
    assertThat(page.getModel()).containsKey("page").doesNotContainKey("chart");
    String log = output.getAll();
    assertThat(log.lines().filter(line -> line.contains("kind=fault")).toList())
        .singleElement()
        .satisfies(line -> {
          assertThat(line).contains("operation=projection.open", "type=IllegalStateException");
          assertThat(line).doesNotContain(SECRET, "赤バラ", "12/21", "12/23");
        });
    assertThat(log).doesNotContain(SECRET);
  }

  @Test
  void ログインがなければログインへ_役割が合わなければ使えない画面へ_グラフ用の値は入らない() {
    count();

    ModelAndView notLoggedIn = controller.open(SessionToken.NONE, null);
    ModelAndView florist = controller.open(accounts.loggedInStaff(Role.FLORIST), null);

    assertThat(notLoggedIn.getViewName()).startsWith("redirect:");
    assertThat(notLoggedIn.getModel()).doesNotContainKey("chart");
    assertThat(florist.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
    assertThat(florist.getModel()).doesNotContainKeys("page", "chart");
  }

  @Test
  void 仕入スタッフと受注スタッフには_同じ内容のグラフ用の値が入る_BR39_6() {
    count();

    StockChart forPurchaser = (StockChart) controller.open(purchaser, null).getModel().get("chart");
    StockChart forClerk =
        (StockChart)
            controller.open(accounts.loggedInStaff(Role.ORDER_CLERK), null).getModel().get("chart");

    assertThat(forClerk).isNotNull().isEqualTo(forPurchaser);
  }

  @Test
  void グラフ用の値がなくても_テンプレートを実際に描くと_表の_14_行が出て_グラフの部分は出ない() throws Exception {
    count();
    ProjectionController broken =
        new ProjectionController(
            pages,
            screen,
            days -> {
              throw new IllegalStateException("グラフだけ失敗");
            });
    ModelAndView page = broken.open(purchaser, null);
    assertThat(page.getModel()).doesNotContainKey("chart");

    String html = render(page);

    assertThat(html.split("data-testid=\"day-row\"", -1)).hasSize(15);
    assertThat(html).contains("data-testid=\"projection-table\"");
    assertThat(html).doesNotContain("chart-section", "<svg", "在庫予定数のグラフ");
  }

  @Test
  void グラフ用の値があるときは_同じ描き方で_グラフの部分が出る() throws Exception {
    count();

    String html = render(controller.open(purchaser, null));

    assertThat(html.split("data-testid=\"day-row\"", -1)).hasSize(15);
    assertThat(html).contains("chart-section", "<svg");
  }

  @Test
  void S_07_の応答の内容の安全の方針は_U6_のままで_style_を許す指定を足していない() {
    count();
    HttpBrowser browser = new HttpBrowser(port).withSession(purchaser);

    HttpBrowser.Page chartPage = browser.get("/staff/projection");

    assertThat(chartPage.status()).isEqualTo(200);
    assertThat(chartPage.body()).contains("chart-section");
    assertThat(chartPage.headers().firstValue("Content-Security-Policy"))
        .contains(
            "default-src 'self'; object-src 'none'; base-uri 'none'; form-action 'self';"
                + " frame-ancestors 'none'");
  }

  /** 画面の部品が作ったモデルを、本物のテンプレートで描きます。 */
  private String render(ModelAndView page) throws Exception {
    MockHttpServletRequest request =
        new MockHttpServletRequest(context.getServletContext(), "GET", "/staff/projection");
    request.setAttribute(DispatcherServlet.WEB_APPLICATION_CONTEXT_ATTRIBUTE, context);
    MockHttpServletResponse response = new MockHttpServletResponse();
    View view = resolver.resolveViewName(page.getViewName(), Locale.JAPAN);
    view.render(page.getModel(), request, response);
    return response.getContentAsString();
  }
}
