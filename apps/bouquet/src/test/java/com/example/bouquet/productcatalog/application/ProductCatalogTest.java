package com.example.bouquet.productcatalog.application;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.bouquet.productcatalog.domain.Bouquet;
import com.example.bouquet.productcatalog.domain.BouquetRepository;
import com.example.bouquet.productcatalog.domain.Material;
import com.example.bouquet.productcatalog.domain.MaterialRepository;
import com.example.bouquet.shared.FieldError;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

@Tag("u1")
@Tag("u3")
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
    // U3 から、欠けている欄と形に合わない欄を、一緒に返す（BR18.4）
    assertThat(errors(catalog.registerMaterial("", "0")))
        .containsExactly(
            FieldError.required("name"), FieldError.notPositiveInteger("shelfLifeDays"));

    assertThat(materials.items).isEmpty();
  }

  @ParameterizedTest
  @ValueSource(strings = {"0", "-1", "1.5", "５", "五日", "99999999999"})
  @DisplayName("品質維持日数が 1 以上の整数でなければ、欄の誤りにし、登録しない（BR1.4、U3 の BR18.3 で欄の誤りに変えた）")
  void refusesMalformedShelfLife(String shelfLifeDays) {
    assertThat(errors(catalog.registerMaterial("バラ（赤）", shelfLifeDays)))
        .containsExactly(FieldError.notPositiveInteger("shelfLifeDays"));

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
            FieldError.emptyRecipe("recipe"));
    String rose = registerMaterial("バラ（赤）", "5").materialId();
    assertThat(
            errors(
                catalog.registerBouquet(
                    input(
                        "花束", "1", line("", "1"), line(rose, "1"), line(rose, " "), line("", "")))))
        .containsExactly(
            FieldError.inRow(0, "materialId", FieldError.Kind.REQUIRED),
            FieldError.inRow(2, "materialId", FieldError.Kind.DUPLICATE_MATERIAL),
            FieldError.inRow(2, "quantity", FieldError.Kind.REQUIRED),
            FieldError.inRow(3, "materialId", FieldError.Kind.REQUIRED),
            FieldError.inRow(3, "quantity", FieldError.Kind.REQUIRED));

    assertThat(bouquets.items).isEmpty();
  }

  @Test
  @DisplayName("価格、本数、花材の重なり、登録のない花材が形に合わなければ、欄の誤りにし、登録しない（BR1.4、U3 の BR19 で欄の誤りに変えた）")
  void refusesMalformedBouquet() {
    String rose = registerMaterial("バラ（赤）", "5").materialId();

    assertThat(errors(catalog.registerBouquet(input("花束", "5,500", line(rose, "1")))))
        .containsExactly(FieldError.notPositiveInteger("price"));
    assertThat(errors(catalog.registerBouquet(input("花束", "100", line(rose, "0")))))
        .containsExactly(FieldError.inRow(0, "quantity", FieldError.Kind.NOT_POSITIVE_INTEGER));
    assertThat(
            errors(catalog.registerBouquet(input("花束", "100", line(rose, "1"), line(rose, "2")))))
        .containsExactly(FieldError.inRow(1, "materialId", FieldError.Kind.DUPLICATE_MATERIAL));
    assertThat(errors(catalog.registerBouquet(input("花束", "-5", line("ない花材", "x")))))
        .containsExactly(
            FieldError.notPositiveInteger("price"),
            FieldError.inRow(0, "materialId", FieldError.Kind.UNKNOWN_MATERIAL),
            FieldError.inRow(0, "quantity", FieldError.Kind.NOT_POSITIVE_INTEGER));

    assertThat(bouquets.items).isEmpty();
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
    public Optional<Material> find(String materialId) {
      return items.stream().filter(item -> item.materialId().equals(materialId)).findFirst();
    }

    @Override
    public boolean add(Material material) {
      items.add(material);
      return true;
    }

    @Override
    public Optional<Material> lock(String materialId, Optional<Duration> wait) {
      return find(materialId);
    }

    @Override
    public boolean update(Material material) {
      items.replaceAll(item -> item.materialId().equals(material.materialId()) ? material : item);
      return true;
    }

    @Override
    public void remove(String materialId) {
      items.removeIf(item -> item.materialId().equals(materialId));
    }

    @Override
    public boolean nameTaken(String name, String exceptMaterialId) {
      return items.stream()
          .anyMatch(
              item -> item.name().equals(name) && !item.materialId().equals(exceptMaterialId));
    }
  }

  private static final class MemoryBouquets implements BouquetRepository {

    private final List<Bouquet> items = new ArrayList<>();

    @Override
    public List<Bouquet> findAll() {
      return List.copyOf(items);
    }

    @Override
    public Optional<Bouquet> find(String bouquetId) {
      return items.stream().filter(item -> item.bouquetId().equals(bouquetId)).findFirst();
    }

    @Override
    public boolean add(Bouquet bouquet, Optional<byte[]> photoBytes, String submissionKey) {
      items.add(bouquet);
      return true;
    }

    @Override
    public Optional<Bouquet> findBySubmissionKey(String submissionKey) {
      return Optional.empty();
    }

    @Override
    public Optional<Bouquet> lock(String bouquetId, Optional<Duration> wait) {
      return find(bouquetId);
    }

    @Override
    public void update(Bouquet bouquet, Optional<byte[]> photoBytes) {
      items.replaceAll(item -> item.bouquetId().equals(bouquet.bouquetId()) ? bouquet : item);
    }

    @Override
    public void remove(String bouquetId) {
      items.removeIf(item -> item.bouquetId().equals(bouquetId));
    }

    @Override
    public Optional<byte[]> photoBytes(String bouquetId) {
      return Optional.empty();
    }

    @Override
    public List<String> namesUsing(String materialId) {
      return List.of();
    }
  }
}
