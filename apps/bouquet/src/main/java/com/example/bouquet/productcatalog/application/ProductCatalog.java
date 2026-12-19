package com.example.bouquet.productcatalog.application;

import com.example.bouquet.productcatalog.domain.Bouquet;
import com.example.bouquet.productcatalog.domain.BouquetRegistration;
import com.example.bouquet.productcatalog.domain.BouquetRepository;
import com.example.bouquet.productcatalog.domain.Material;
import com.example.bouquet.productcatalog.domain.MaterialRegistration;
import com.example.bouquet.productcatalog.domain.MaterialRepository;
import com.example.bouquet.shared.FieldError;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 花材と花束の登録と一覧（CT2、CT3）。 */
@Service
public class ProductCatalog {

  private final MaterialRepository materials;
  private final BouquetRepository bouquets;

  /** 保存先を受け取る。 */
  public ProductCatalog(MaterialRepository materials, BouquetRepository bouquets) {
    this.materials = materials;
    this.bouquets = bouquets;
  }

  /** すべての花材を、登録した順に返す。 */
  public List<MaterialView> listMaterials() {
    return materials.findAll().stream().map(MaterialView::of).toList();
  }

  /** 「出さない」も含むすべての花束を、登録した順に返す。 */
  public List<BouquetView> listBouquets() {
    return bouquets.findAll().stream().map(BouquetView::of).toList();
  }

  /** 「出す」の花束だけを、登録した順に返す（BR2.2）。 */
  public List<ListedBouquetView> listListedBouquets() {
    return bouquets.findAll().stream()
        .filter(Bouquet::listed)
        .map(bouquet -> new ListedBouquetView(bouquet.bouquetId(), bouquet.name(), bouquet.price()))
        .toList();
  }

  /** 「出さない」も含めて、花束の今の内容を返す。なければ空。 */
  public Optional<BouquetView> getBouquet(String bouquetId) {
    return bouquets.findAll().stream()
        .filter(bouquet -> bouquet.bouquetId().equals(bouquetId))
        .findFirst()
        .map(BouquetView::of);
  }

  /** 花材を登録する。形に合わない値なら、何も変えずに {@link MalformedInput} にする。 */
  @Transactional
  public CatalogSaveResult<MaterialView> registerMaterial(String name, String shelfLifeDays) {
    MaterialRegistration registration = new MaterialRegistration(name, shelfLifeDays);
    List<FieldError> errors = registration.errors();
    if (!errors.isEmpty()) {
      return new CatalogSaveResult.InvalidInput<>(errors);
    }
    refuseMalformed(registration.malformedFields());
    Material material = registration.toMaterial(newId());
    materials.add(material);
    return new CatalogSaveResult.Saved<>(MaterialView.of(material));
  }

  /** 花束を登録する。形に合わない値なら、何も変えずに {@link MalformedInput} にする。 */
  @Transactional
  public CatalogSaveResult<BouquetView> registerBouquet(BouquetInput input) {
    BouquetRegistration registration =
        new BouquetRegistration(
            input.name(),
            input.price(),
            input.recipe().stream()
                .map(line -> new BouquetRegistration.Line(line.materialId(), line.quantity()))
                .toList(),
            input.listed());
    List<FieldError> errors = registration.errors();
    if (!errors.isEmpty()) {
      return new CatalogSaveResult.InvalidInput<>(errors);
    }
    refuseMalformed(registration.malformedFields(materialIds()));
    Bouquet bouquet = registration.toBouquet(newId());
    bouquets.add(bouquet);
    return new CatalogSaveResult.Saved<>(BouquetView.of(bouquet));
  }

  private Set<String> materialIds() {
    return materials.findAll().stream().map(Material::materialId).collect(Collectors.toSet());
  }

  private static void refuseMalformed(List<String> fields) {
    if (!fields.isEmpty()) {
      throw new MalformedInput(fields);
    }
  }

  private static String newId() {
    return UUID.randomUUID().toString();
  }
}
