package com.example.bouquet.productcatalog.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.bouquet.TestPhotos;
import com.example.bouquet.bootstrap.DatabaseFile;
import com.example.bouquet.bootstrap.DatabaseSchema;
import com.example.bouquet.productcatalog.domain.Bouquet;
import com.example.bouquet.productcatalog.domain.BouquetPhoto;
import com.example.bouquet.productcatalog.domain.BouquetRepository;
import com.example.bouquet.productcatalog.domain.Material;
import com.example.bouquet.productcatalog.domain.MaterialRepository;
import com.example.bouquet.productcatalog.domain.PhotoFormat;
import com.example.bouquet.productcatalog.domain.RecipeLine;
import com.zaxxer.hikari.HikariDataSource;
import java.nio.file.Path;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.JdbcTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@Tag("u1")
@Tag("u3")
@DisplayName("花材と花束の保存")
class CatalogRepositoriesTest {

  private static final Material ROSE = new Material("z-rose", "バラ（赤）", 5, 1);
  private static final Material GYPSOPHILA = new Material("a-gyp", "カスミソウ", 7, 1);
  private static final OffsetDateTime CHANGED_AT =
      OffsetDateTime.parse("2026-12-23T10:00:00+09:00");

  @TempDir Path varDir;

  private HikariDataSource dataSource;
  private MaterialRepository materials;
  private BouquetRepository bouquets;

  @BeforeEach
  void open() {
    reopen();
    new DatabaseSchema(JdbcClient.create(dataSource)).prepare();
  }

  @AfterEach
  void close() {
    dataSource.close();
  }

  @Test
  @DisplayName("花材は、番号や名前の順ではなく、登録した順に読める")
  void listsMaterialsInRegisteredOrder() {
    materials.add(ROSE);
    materials.add(GYPSOPHILA);

    assertThat(materials.findAll()).containsExactly(ROSE, GYPSOPHILA);
  }

  @Test
  @DisplayName("花束は、構成の並びのまま、登録した順に読める")
  void listsBouquetsInRegisteredOrder() {
    addMaterials();
    Bouquet spring = bouquet("z", new RecipeLine("z-rose", 5), new RecipeLine("a-gyp", 3));
    Bouquet white = bouquet("a", new RecipeLine("a-gyp", 10));

    addBouquet(spring);
    addBouquet(white);

    assertThat(bouquets.findAll()).containsExactly(spring, white);
  }

  @Test
  @DisplayName("ファイルを開き直しても、同じ内容と順で読める")
  void keepsContentsAfterReopen() {
    addMaterials();
    Bouquet spring = bouquet("b", new RecipeLine("z-rose", 5), new RecipeLine("a-gyp", 3));
    addBouquet(spring);

    dataSource.close();
    reopen();
    Material tulip = new Material("m-tulip", "チューリップ", 5, 1);
    materials.add(tulip);

    assertThat(materials.findAll()).containsExactly(ROSE, GYPSOPHILA, tulip);
    assertThat(bouquets.findAll()).containsExactly(spring);
  }

  @Test
  @DisplayName("引用符や命令に見える名前も、文字のまま保存する")
  void keepsSpecialCharacters() {
    String name = "'); DROP TABLE material; -- \"<b>バラ</b>\" 🌹";
    materials.add(new Material("m-1", name, 5, 1));
    addBouquet(new Bouquet("b-1", name, 100, List.of(new RecipeLine("m-1", 1)), false, 1));

    assertThat(materials.findAll()).extracting(Material::name).containsExactly(name);
    assertThat(bouquets.findAll()).extracting(Bouquet::name).containsExactly(name);
  }

  @Test
  @DisplayName("100 KB 近い長い名前でも、保存先の誤りにならない")
  void acceptsLongName() {
    String name = "花".repeat(33_000);

    materials.add(new Material("m-1", name, 5, 1));

    assertThat(materials.findAll()).extracting(Material::name).containsExactly(name);
  }

  @Test
  @DisplayName("構成の途中で失敗したら、花束も残らない")
  void leavesNothingWhenRecipeFails() {
    addMaterials();
    Bouquet broken = bouquet("b", new RecipeLine("z-rose", 5), new RecipeLine("ない花材", 3));
    TransactionTemplate unit = new TransactionTemplate(new JdbcTransactionManager(dataSource));

    assertThatThrownBy(() -> unit.executeWithoutResult(_ -> addBouquet(broken)))
        .isInstanceOf(DataIntegrityViolationException.class);

    assertThat(bouquets.findAll()).isEmpty();
  }

  @Test
  @Tag("u3")
  @DisplayName("花材を直すと、版の番号と最後に変えた日時が残る。ほかの花材と同じ名前は、書き換えずに偽を返す（RD26）")
  void updatesMaterialAndRefusesDuplicateName() {
    addMaterials();
    Material changed =
        new Material("z-rose", "バラ（白）", 4, Optional.of(CHANGED_AT), ROSE.version() + 1);
    TransactionTemplate unit = new TransactionTemplate(new JdbcTransactionManager(dataSource));

    assertThat(materials.update(changed)).isTrue();
    assertThat(materials.find("z-rose")).contains(changed);
    assertThat(materials.add(new Material("m-same", "カスミソウ", 5, 1))).isFalse();
    assertThat(
            materials.update(
                new Material("z-rose", "カスミソウ", 4, Optional.of(CHANGED_AT), changed.version() + 1)))
        .isFalse();
    assertThat(materials.nameTaken("カスミソウ", "z-rose")).isTrue();
    assertThat(materials.nameTaken("カスミソウ", "a-gyp")).isFalse();
    Optional<Material> missing = unit.execute(_ -> materials.lock("ない花材", Optional.empty()));
    assertThat(missing).isEmpty();
    assertThatThrownBy(() -> materials.lock("z-rose", Optional.empty()))
        .isInstanceOf(IllegalStateException.class);
  }

  @Test
  @Tag("u3")
  @DisplayName("写真は花束と一緒に書き、一覧では中身を読まない。取り替え、説明だけの変更、除くができる（RD27、PD13）")
  void writesPhotoRows() {
    addMaterials();
    byte[] jpeg = TestPhotos.jpeg(20, 10);
    BouquetPhoto photo = new BouquetPhoto(PhotoFormat.JPEG, jpeg.length, 20, 10, "赤い花束");
    Bouquet spring = withPhoto(bouquet("b", new RecipeLine("z-rose", 5)), Optional.of(photo));

    assertThat(bouquets.add(spring, Optional.of(jpeg), "印-1")).isTrue();
    assertThat(bouquets.findAll()).containsExactly(spring);
    assertThat(bouquets.photoBytes("b"))
        .hasValueSatisfying(bytes -> assertThat(bytes).isEqualTo(jpeg));
    assertThat(bouquets.findBySubmissionKey("印-1")).contains(spring);
    assertThat(bouquets.add(bouquet("c", new RecipeLine("a-gyp", 1)), Optional.empty(), "印-1"))
        .isFalse();

    BouquetPhoto described = new BouquetPhoto(PhotoFormat.JPEG, jpeg.length, 20, 10, "白い花束");
    bouquets.update(withPhoto(spring, Optional.of(described)), Optional.empty());
    assertThat(bouquets.find("b").flatMap(Bouquet::photo)).contains(described);
    assertThat(bouquets.photoBytes("b"))
        .hasValueSatisfying(bytes -> assertThat(bytes).isEqualTo(jpeg));

    byte[] png = TestPhotos.png(8, 6);
    BouquetPhoto replaced = new BouquetPhoto(PhotoFormat.PNG, png.length, 8, 6, "青い花束");
    bouquets.update(withPhoto(spring, Optional.of(replaced)), Optional.of(png));
    assertThat(bouquets.photoBytes("b"))
        .hasValueSatisfying(bytes -> assertThat(bytes).isEqualTo(png));

    bouquets.update(withPhoto(spring, Optional.empty()), Optional.empty());
    assertThat(bouquets.photoBytes("b")).isEmpty();
    assertThat(bouquets.namesUsing("z-rose")).containsExactly("花束 b");
  }

  @Test
  @Tag("u3")
  @DisplayName("押さえる読み方は、待つ時間を 0.1 秒単位で FOR UPDATE WAIT に渡す（RD23）")
  void waitsInTenthsOfSecond() {
    assertThat(RowLocks.forUpdate(Optional.empty())).isEqualTo(" FOR UPDATE");
    assertThat(RowLocks.forUpdate(Optional.of(Duration.ofMillis(2000))))
        .isEqualTo(" FOR UPDATE WAIT 2.0");
    assertThat(RowLocks.forUpdate(Optional.of(Duration.ofMillis(666))))
        .isEqualTo(" FOR UPDATE WAIT 0.7");
    assertThat(RowLocks.forUpdate(Optional.of(Duration.ZERO))).isEqualTo(" FOR UPDATE WAIT 0.1");
  }

  private static Bouquet withPhoto(Bouquet bouquet, Optional<BouquetPhoto> photo) {
    return new Bouquet(
        bouquet.bouquetId(),
        bouquet.name(),
        bouquet.price(),
        bouquet.recipe(),
        bouquet.listed(),
        photo,
        Optional.empty(),
        bouquet.version());
  }

  private void addBouquet(Bouquet bouquet) {
    bouquets.add(bouquet, Optional.empty(), "");
  }

  private void addMaterials() {
    materials.add(ROSE);
    materials.add(GYPSOPHILA);
  }

  private static Bouquet bouquet(String id, RecipeLine... recipe) {
    return new Bouquet(id, "花束 " + id, 5_500, List.of(recipe), true, 1);
  }

  private void reopen() {
    dataSource = DatabaseFile.dataSource(varDir);
    JdbcClient client = JdbcClient.create(dataSource);
    materials = new JdbcMaterialRepository(client);
    bouquets = new JdbcBouquetRepository(client);
  }
}
