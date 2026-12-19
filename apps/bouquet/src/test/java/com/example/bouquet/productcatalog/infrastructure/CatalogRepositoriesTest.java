package com.example.bouquet.productcatalog.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.bouquet.bootstrap.DatabaseFile;
import com.example.bouquet.bootstrap.DatabaseSchema;
import com.example.bouquet.productcatalog.domain.Bouquet;
import com.example.bouquet.productcatalog.domain.BouquetRepository;
import com.example.bouquet.productcatalog.domain.Material;
import com.example.bouquet.productcatalog.domain.MaterialRepository;
import com.example.bouquet.productcatalog.domain.RecipeLine;
import com.zaxxer.hikari.HikariDataSource;
import java.nio.file.Path;
import java.util.List;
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
@DisplayName("花材と花束の保存")
class CatalogRepositoriesTest {

  private static final Material ROSE = new Material("z-rose", "バラ（赤）", 5, 1);
  private static final Material GYPSOPHILA = new Material("a-gyp", "カスミソウ", 7, 1);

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

    bouquets.add(spring);
    bouquets.add(white);

    assertThat(bouquets.findAll()).containsExactly(spring, white);
  }

  @Test
  @DisplayName("ファイルを開き直しても、同じ内容と順で読める")
  void keepsContentsAfterReopen() {
    addMaterials();
    Bouquet spring = bouquet("b", new RecipeLine("z-rose", 5), new RecipeLine("a-gyp", 3));
    bouquets.add(spring);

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
    bouquets.add(new Bouquet("b-1", name, 100, List.of(new RecipeLine("m-1", 1)), false, 1));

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

    assertThatThrownBy(() -> unit.executeWithoutResult(_ -> bouquets.add(broken)))
        .isInstanceOf(DataIntegrityViolationException.class);

    assertThat(bouquets.findAll()).isEmpty();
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
