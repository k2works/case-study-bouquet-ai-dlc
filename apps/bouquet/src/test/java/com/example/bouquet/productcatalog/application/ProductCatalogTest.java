package com.example.bouquet.productcatalog.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.bouquet.productcatalog.domain.Bouquet;
import com.example.bouquet.productcatalog.domain.BouquetRepository;
import com.example.bouquet.productcatalog.domain.Material;
import com.example.bouquet.productcatalog.domain.MaterialRepository;
import com.example.bouquet.shared.FieldError;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

@Tag("u1")
@DisplayName("花材と花束の登録の決まり")
class ProductCatalogTest {

  private final MemoryMaterials materials = new MemoryMaterials();
  private final MemoryBouquets bouquets = new MemoryBouquets();
  private final ProductCatalog catalog = new ProductCatalog(materials, bouquets);

  @Test
  @DisplayName("花材を登録すると、番号と最初の版が付き、登録した順の一覧に入る（AC1.1.1）")
  void registersMaterials() {
    MaterialView rose = registerMaterial("バラ（赤）", "5");
    MaterialView gypsophila = registerMaterial("カスミソウ", "7");

    assertThat(rose.name()).isEqualTo("バラ（赤）");
    assertThat(rose.shelfLifeDays()).isEqualTo(5);
    assertThat(rose.version()).isEqualTo(1);
    assertThat(rose.materialId()).isNotBlank().isNotEqualTo(gypsophila.materialId());
    assertThat(catalog.listMaterials()).containsExactly(rose, gypsophila);
  }

  @Test
  @DisplayName("名前の前後の空白だけを除き、途中の空白は残す（BR1.2）")
  void stripsNames() {
    MaterialView material = registerMaterial(" 　ユリ　（ 白 ） ", " 10 ");
    BouquetView bouquet =
        saved(
            catalog.registerBouquet(input("　春 の花束 ", "5500", line(material.materialId(), " 3 "))));

    assertThat(material.name()).isEqualTo("ユリ　（ 白 ）");
    assertThat(bouquet.name()).isEqualTo("春 の花束");
  }

  @Test
  @DisplayName("花材の欠けている欄を、すべて返し、登録しない（BR1.1）")
  void returnsEveryMissingMaterialField() {
    assertThat(errors(catalog.registerMaterial(" 　", null)))
        .containsExactly(FieldError.required("name"), FieldError.required("shelfLifeDays"));
    assertThat(errors(catalog.registerMaterial("", "0")))
        .containsExactly(FieldError.required("name"));

    assertThat(materials.items).isEmpty();
  }

  @ParameterizedTest
  @ValueSource(strings = {"0", "-1", "1.5", "５", "五日", "99999999999"})
  @DisplayName("品質維持日数が 1 以上の整数でなければ、欄の名前だけを知らせ、登録しない（BR1.4）")
  void refusesMalformedShelfLife(String shelfLifeDays) {
    assertThatThrownBy(() -> catalog.registerMaterial("バラ（赤）", shelfLifeDays))
        .isInstanceOfSatisfying(
            MalformedInput.class,
            malformed -> assertThat(malformed.fields()).containsExactly("shelfLifeDays"))
        .hasMessageNotContaining(shelfLifeDays);

    assertThat(materials.items).isEmpty();
  }

  @Test
  @DisplayName("花束を、構成と、商品一覧に出すかと一緒に登録する（AC1.2.1）")
  void registersBouquets() {
    String rose = registerMaterial("バラ（赤）", "5").materialId();
    String gypsophila = registerMaterial("カスミソウ", "7").materialId();

    BouquetView spring =
        saved(
            catalog.registerBouquet(
                input("春のバラの花束", "5500", line(rose, "5"), line(gypsophila, "3"))));
    BouquetView hidden =
        saved(
            catalog.registerBouquet(
                new BouquetInput("赤いバラの花束", "8800", List.of(line(rose, "10")), false)));

    assertThat(spring.price()).isEqualTo(5_500);
    assertThat(spring.recipe())
        .containsExactly(new BouquetView.Line(rose, 5), new BouquetView.Line(gypsophila, 3));
    assertThat(spring.listed()).isTrue();
    assertThat(hidden.listed()).isFalse();
    assertThat(catalog.listBouquets()).containsExactly(spring, hidden);
  }

  @Test
  @DisplayName("得意先に見せる花束は「出す」だけ。番号で探すときは「出さない」も見つかる（BR2.2）")
  void separatesListedBouquets() {
    String rose = registerMaterial("バラ（赤）", "5").materialId();
    BouquetView spring = saved(catalog.registerBouquet(input("春のバラの花束", "5500", line(rose, "5"))));
    BouquetView hidden =
        saved(
            catalog.registerBouquet(
                new BouquetInput("赤いバラの花束", "8800", List.of(line(rose, "10")), false)));
    BouquetView small = saved(catalog.registerBouquet(input("小さな花束", "1000", line(rose, "1"))));

    assertThat(catalog.listListedBouquets())
        .containsExactly(
            new ListedBouquetView(spring.bouquetId(), "春のバラの花束", 5_500),
            new ListedBouquetView(small.bouquetId(), "小さな花束", 1_000));
    assertThat(catalog.getBouquet(hidden.bouquetId())).contains(hidden);
    assertThat(catalog.getBouquet("ない花束")).isEmpty();
  }

  @Test
  @DisplayName("花束の欠けている欄を、行の番号を付けてすべて返し、登録しない（BR2.1）")
  void returnsEveryMissingBouquetField() {
    assertThat(errors(catalog.registerBouquet(input(" ", ""))))
        .containsExactly(
            FieldError.required("name"),
            FieldError.required("price"),
            FieldError.required("recipe"));
    assertThat(
            errors(
                catalog.registerBouquet(
                    input("花束", "0", line("", "1"), line("m", "1"), line("m", " "), line("", "")))))
        .containsExactly(
            FieldError.inRow(0, "materialId", FieldError.Kind.REQUIRED),
            FieldError.inRow(2, "quantity", FieldError.Kind.REQUIRED),
            FieldError.inRow(3, "materialId", FieldError.Kind.REQUIRED),
            FieldError.inRow(3, "quantity", FieldError.Kind.REQUIRED));

    assertThat(bouquets.items).isEmpty();
  }

  @Test
  @DisplayName("価格、本数、花材の重なり、登録のない花材が形に合わなければ、登録しない（BR1.4）")
  void refusesMalformedBouquet() {
    String rose = registerMaterial("バラ（赤）", "5").materialId();

    assertMalformed(input("花束", "0", line(rose, "1")), "price");
    assertMalformed(input("花束", "5,500", line(rose, "1")), "price");
    assertMalformed(input("花束", "100", line(rose, "0")), "recipe.quantity");
    assertMalformed(input("花束", "100", line(rose, "1"), line(rose, "2")), "recipe.materialId");
    assertMalformed(input("花束", "100", line("ない花材", "1")), "recipe.materialId");
    assertMalformed(
        input("花束", "-5", line("ない花材", "x")), "price", "recipe.materialId", "recipe.quantity");

    assertThat(bouquets.items).isEmpty();
  }

  private void assertMalformed(BouquetInput input, String... fields) {
    assertThatThrownBy(() -> catalog.registerBouquet(input))
        .as(input.toString())
        .isInstanceOfSatisfying(
            MalformedInput.class,
            malformed -> assertThat(malformed.fields()).containsExactly(fields));
  }

  private MaterialView registerMaterial(String name, String shelfLifeDays) {
    return saved(catalog.registerMaterial(name, shelfLifeDays));
  }

  private static BouquetInput input(String name, String price, BouquetInput.Line... recipe) {
    return new BouquetInput(name, price, List.of(recipe), true);
  }

  private static BouquetInput.Line line(String materialId, String quantity) {
    return new BouquetInput.Line(materialId, quantity);
  }

  private static <T> T saved(CatalogSaveResult<T> result) {
    assertThat(result).isInstanceOf(CatalogSaveResult.Saved.class);
    return ((CatalogSaveResult.Saved<T>) result).item();
  }

  private static <T> List<FieldError> errors(CatalogSaveResult<T> result) {
    assertThat(result).isInstanceOf(CatalogSaveResult.InvalidInput.class);
    return ((CatalogSaveResult.InvalidInput<T>) result).errors();
  }

  private static final class MemoryMaterials implements MaterialRepository {

    private final List<Material> items = new ArrayList<>();

    @Override
    public List<Material> findAll() {
      return List.copyOf(items);
    }

    @Override
    public void add(Material material) {
      items.add(material);
    }
  }

  private static final class MemoryBouquets implements BouquetRepository {

    private final List<Bouquet> items = new ArrayList<>();

    @Override
    public List<Bouquet> findAll() {
      return List.copyOf(items);
    }

    @Override
    public void add(Bouquet bouquet) {
      items.add(bouquet);
    }
  }
}
