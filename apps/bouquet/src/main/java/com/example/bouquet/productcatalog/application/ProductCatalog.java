package com.example.bouquet.productcatalog.application;

import com.example.bouquet.productcatalog.domain.Bouquet;
import com.example.bouquet.productcatalog.domain.BouquetPhoto;
import com.example.bouquet.productcatalog.domain.BouquetRegistration;
import com.example.bouquet.productcatalog.domain.BouquetRepository;
import com.example.bouquet.productcatalog.domain.ImageDecoder;
import com.example.bouquet.productcatalog.domain.Material;
import com.example.bouquet.productcatalog.domain.MaterialRegistration;
import com.example.bouquet.productcatalog.domain.MaterialRepository;
import com.example.bouquet.productcatalog.domain.PhotoCheck;
import com.example.bouquet.productcatalog.domain.PhotoCheckResult;
import com.example.bouquet.productcatalog.domain.PhotoDecoderBusy;
import com.example.bouquet.productcatalog.domain.UpdateCheck;
import com.example.bouquet.shared.FieldError;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionOperations;
import org.springframework.transaction.support.TransactionTemplate;

/** 花材と花束の登録、変更、一覧と、行を押さえる操作（CT2、CT3）。 */
@Service
public class ProductCatalog {

  /** 写真を預けるときに、読み解きの席を待つ時間（SC7）。 */
  static final Duration CHECK_WAIT = Duration.ofSeconds(5);

  /** 花束を保存するときに、読み解きの席を待つ時間（SC7）。 */
  static final Duration SAVE_WAIT = Duration.ofMillis(1500);

  /** 花束を保存するときに、行を押さえるのを待つ時間の合計（RD23）。 */
  static final Duration ROW_BUDGET = Duration.ofSeconds(2);

  private static final String NAME = "name";

  private final MaterialRepository materials;
  private final BouquetRepository bouquets;
  private final PhotoSeats seats;
  private final TransactionOperations transactions;

  /** 保存先だけを受け取る。ひとまとまりを使わない試験のためのもの。 */
  public ProductCatalog(MaterialRepository materials, BouquetRepository bouquets) {
    this(materials, bouquets, new PhotoSeats(), TransactionOperations.withoutTransaction());
  }

  /** 保存先と、読み解きの席と、ひとまとまりの仕組みを受け取る。 */
  @Autowired
  public ProductCatalog(
      MaterialRepository materials,
      BouquetRepository bouquets,
      PhotoSeats seats,
      PlatformTransactionManager transactionManager) {
    this(materials, bouquets, seats, new TransactionTemplate(transactionManager));
  }

  private ProductCatalog(
      MaterialRepository materials,
      BouquetRepository bouquets,
      PhotoSeats seats,
      TransactionOperations transactions) {
    this.materials = materials;
    this.bouquets = bouquets;
    this.seats = seats;
    this.transactions = transactions;
  }

  /** すべての花材を、登録した順に返す。 */
  public List<MaterialView> listMaterials() {
    return materials.findAll().stream().map(MaterialView::of).toList();
  }

  /** 花材があるか。行は押さえない。 */
  public boolean hasMaterial(String materialId) {
    return materials.find(materialId).isPresent();
  }

  /** 「出さない」も含むすべての花束を、登録した順に返す。 */
  public List<BouquetView> listBouquets() {
    return bouquets.findAll().stream().map(BouquetView::of).toList();
  }

  /** 「出す」の花束だけを、登録した順に返す（BR2.2）。写真は説明だけを渡す（BR20.7）。 */
  public List<ListedBouquetView> listListedBouquets() {
    return bouquets.findAll().stream()
        .filter(Bouquet::listed)
        .map(bouquet ->
            new ListedBouquetView(
                bouquet.bouquetId(),
                bouquet.name(),
                bouquet.price(),
                bouquet.photo().map(BouquetPhoto::description)))
        .toList();
  }

  /** 「出さない」も含めて、花束の今の内容を返す。なければ空。 */
  public Optional<BouquetView> getBouquet(String bouquetId) {
    return bouquets.find(bouquetId).map(BouquetView::of);
  }

  /** 花束の写真の中身を返す。花束か写真がなければ空（CT2）。 */
  public Optional<PhotoContent> getPhoto(String bouquetId) {
    Optional<BouquetPhoto> photo = bouquets.find(bouquetId).flatMap(Bouquet::photo);
    if (photo.isEmpty()) {
      return Optional.empty();
    }
    String mediaType = photo.get().format().mediaType();
    return bouquets.photoBytes(bouquetId).map(bytes -> new PhotoContent(mediaType, bytes));
  }

  /** 花材を構成に入れている花束の名前を、登録した順に返す。 */
  public List<String> findBouquetsUsingMaterial(String materialId) {
    return bouquets.namesUsing(materialId);
  }

  /** 花材を登録する。誤りがあれば、すべて返し、何も変えない（BR18）。 */
  public CatalogSaveResult<MaterialView> registerMaterial(String name, String shelfLifeDays) {
    MaterialRegistration registration = new MaterialRegistration(name, shelfLifeDays);
    List<FieldError> errors = withDuplicateName(registration.validate(), registration.name(), "");
    if (!errors.isEmpty()) {
      return new CatalogSaveResult.InvalidInput<>(errors);
    }
    Material material = registration.toMaterial(newId());
    // 同時に同じ名前を登録したときは、名前の制約が 1 件だけを通す（RD26）
    boolean added = inTransaction(() -> materials.add(material));
    return added ? new CatalogSaveResult.Saved<>(MaterialView.of(material)) : duplicateName();
  }

  /** 花材を直す。notFound、invalidInput、conflict の順に確かめる（BR18.5、BR18.6）。 */
  public CatalogSaveResult<MaterialView> updateMaterial(
      String materialId,
      String name,
      String shelfLifeDays,
      String expectedVersion,
      OffsetDateTime now) {
    MaterialRegistration registration = new MaterialRegistration(name, shelfLifeDays);
    try {
      return inTransaction(() ->
          updateLockedMaterial(
              materialId, registration, UpdateCheck.version(expectedVersion), now));
    } catch (PessimisticLockingFailureException timeout) {
      return new CatalogSaveResult.Busy<>(CatalogSaveResult.BusyReason.ROW);
    }
  }

  private CatalogSaveResult<MaterialView> updateLockedMaterial(
      String materialId,
      MaterialRegistration registration,
      OptionalInt expectedVersion,
      OffsetDateTime now) {
    Optional<Material> current = materials.lock(materialId, Optional.empty());
    if (current.isEmpty()) {
      return new CatalogSaveResult.NotFound<>();
    }
    List<FieldError> errors =
        withDuplicateName(registration.validate(), registration.name(), materialId);
    UpdateCheck check =
        UpdateCheck.decide(
            true, !errors.isEmpty(), matches(expectedVersion, current.get().version()), false);
    if (check == UpdateCheck.INVALID_INPUT) {
      return new CatalogSaveResult.InvalidInput<>(errors);
    }
    if (check == UpdateCheck.CONFLICT) {
      return new CatalogSaveResult.Conflict<>(MaterialView.of(current.get()));
    }
    Material entered = registration.toMaterial(materialId);
    Material next =
        new Material(
            materialId,
            entered.name(),
            entered.shelfLifeDays(),
            Optional.of(now),
            current.get().version() + 1);
    return materials.update(next)
        ? new CatalogSaveResult.Saved<>(MaterialView.of(next))
        : duplicateName();
  }

  /** 写真を預ける前に確かめる。席が 5 秒空かなければ busy（SC7、CT3）。 */
  public PhotoCheckAnswer checkPhoto(byte[] bytes, boolean screenUnreadable) {
    PhotoCheckResult result;
    try {
      result = check(bytes, screenUnreadable, CHECK_WAIT);
    } catch (PhotoDecoderBusy busy) {
      return new PhotoCheckAnswer.Busy();
    }
    if (result instanceof PhotoCheckResult.Ok ok) {
      return new PhotoCheckAnswer.Ok(ok.format().code(), ok.width(), ok.height());
    }
    return new PhotoCheckAnswer.InvalidInput(((PhotoCheckResult.Invalid) result).errors());
  }

  /**
   * 花束を登録する（RD27）。送り直しの印の花束がすでにあれば、確かめずにその花束を返す。
   *
   * <p>写真はひとまとまりの外で確かめ、構成の花材を押さえてから保存する。2 秒押さえられなければ、何も保存せずに busy。
   */
  public CatalogSaveResult<BouquetView> registerBouquet(BouquetInput input) {
    Optional<BouquetView> resent = resent(input.submissionKey());
    if (resent.isPresent()) {
      return new CatalogSaveResult.Saved<>(resent.get());
    }
    BouquetRegistration registration = registration(input);
    try {
      Optional<PhotoCheckResult> checked = checkReplacement(input.photo());
      PhotoPlan photo = PhotoPlan.of(input.photo(), Optional.empty(), checked);
      CatalogSaveResult<BouquetView> result =
          inTransaction(() -> registerLocked(registration, photo, input.submissionKey()));
      return result != null ? result : resentOrBusy(input.submissionKey());
    } catch (PhotoDecoderBusy busy) {
      return new CatalogSaveResult.Busy<>(CatalogSaveResult.BusyReason.PHOTO);
    } catch (PessimisticLockingFailureException timeout) {
      return new CatalogSaveResult.Busy<>(CatalogSaveResult.BusyReason.ROW);
    }
  }

  /** 押さえてから確かめて書く。印の制約に当たったら null を返し、ひとまとまりの外で読み直す。 */
  private CatalogSaveResult<BouquetView> registerLocked(
      BouquetRegistration registration, PhotoPlan photo, String submissionKey) {
    Set<String> locked =
        lockMaterials(recipeIds(registration), perRow(recipeIds(registration).size()));
    // 1 回目が同じ花材を押さえていれば、その確定を待ったあとなので、ここで見つかる
    Optional<BouquetView> resent = resent(submissionKey);
    if (resent.isPresent()) {
      return new CatalogSaveResult.Saved<>(resent.get());
    }
    List<FieldError> errors = errors(registration, locked, photo);
    if (!errors.isEmpty()) {
      return new CatalogSaveResult.InvalidInput<>(errors);
    }
    Bouquet entered = registration.toBouquet(newId());
    Bouquet bouquet =
        new Bouquet(
            entered.bouquetId(),
            entered.name(),
            entered.price(),
            entered.recipe(),
            entered.listed(),
            photo.photo(),
            Optional.empty(),
            1);
    if (!bouquets.add(bouquet, photo.bytes(), submissionKey)) {
      return null;
    }
    return new CatalogSaveResult.Saved<>(BouquetView.of(bouquet));
  }

  /** 花束を直す。notFound、invalidInput、conflict の順に確かめる。写真を中身なしで取り替える押し直しは conflict（BR19.5、RD27）。 */
  public CatalogSaveResult<BouquetView> updateBouquet(
      String bouquetId, BouquetInput input, String expectedVersion, OffsetDateTime now) {
    BouquetRegistration registration = registration(input);
    try {
      Optional<PhotoCheckResult> checked = checkReplacement(input.photo());
      return inTransaction(() ->
          updateLockedBouquet(
              bouquetId,
              registration,
              input.photo(),
              checked,
              UpdateCheck.version(expectedVersion),
              now));
    } catch (PhotoDecoderBusy busy) {
      return new CatalogSaveResult.Busy<>(CatalogSaveResult.BusyReason.PHOTO);
    } catch (PessimisticLockingFailureException timeout) {
      return new CatalogSaveResult.Busy<>(CatalogSaveResult.BusyReason.ROW);
    }
  }

  private CatalogSaveResult<BouquetView> updateLockedBouquet(
      String bouquetId,
      BouquetRegistration registration,
      PhotoInput photoInput,
      Optional<PhotoCheckResult> checked,
      OptionalInt expectedVersion,
      OffsetDateTime now) {
    Duration bouquetWait = perRow(recipeIds(registration).size() + 1);
    Optional<Bouquet> current = bouquets.lock(bouquetId, Optional.of(bouquetWait));
    if (current.isEmpty()) {
      return new CatalogSaveResult.NotFound<>();
    }
    // 直す前と直したあとの構成の花材を、合わせて番号の小さい順に押さえる（RD23）。残りの時間を行の数で分ける
    Set<String> materialIds = new LinkedHashSet<>(current.get().materialIds());
    materialIds.addAll(recipeIds(registration));
    Duration perRow = ROW_BUDGET.minus(bouquetWait).dividedBy(Math.max(materialIds.size(), 1));
    Set<String> locked = lockMaterials(materialIds, perRow);
    PhotoPlan photo = PhotoPlan.of(photoInput, current.get().photo(), checked);
    List<FieldError> errors = errors(registration, locked, photo);
    UpdateCheck check =
        UpdateCheck.decide(
            true,
            !errors.isEmpty(),
            matches(expectedVersion, current.get().version()),
            photoInput.replacesWithoutBytes());
    if (check == UpdateCheck.INVALID_INPUT) {
      return new CatalogSaveResult.InvalidInput<>(errors);
    }
    if (check == UpdateCheck.CONFLICT) {
      return new CatalogSaveResult.Conflict<>(BouquetView.of(current.get()));
    }
    Bouquet entered = registration.toBouquet(bouquetId);
    Bouquet next =
        new Bouquet(
            bouquetId,
            entered.name(),
            entered.price(),
            entered.recipe(),
            entered.listed(),
            photo.photo(),
            Optional.of(now),
            current.get().version() + 1);
    bouquets.update(next, photo.bytes());
    return new CatalogSaveResult.Saved<>(BouquetView.of(next));
  }

  /**
   * 花材の行を、番号の小さい順に 1 行ずつ押さえる。今ある花材の番号を返す。呼んだ側のひとまとまりの中でだけ使う（RD23、RD24）。
   *
   * <p>待つ時間は、保存先の決まった時間（U1 と U2 のまま）。
   */
  public Set<String> lockMaterials(Collection<String> materialIds) {
    return lockMaterials(materialIds, Optional.empty());
  }

  private Set<String> lockMaterials(Collection<String> materialIds, Duration perRow) {
    return lockMaterials(materialIds, Optional.of(perRow));
  }

  private Set<String> lockMaterials(Collection<String> materialIds, Optional<Duration> wait) {
    Set<String> locked = new LinkedHashSet<>();
    for (String materialId : materialIds.stream().sorted().distinct().toList()) {
      materials.lock(materialId, wait).ifPresent(material -> locked.add(material.materialId()));
    }
    return locked;
  }

  /** 花束の行を押さえて読む。消えていれば空。呼んだ側のひとまとまりの中でだけ使う（RD23）。 */
  public Optional<BouquetView> lockBouquet(String bouquetId) {
    return bouquets.lock(bouquetId, Optional.empty()).map(BouquetView::of);
  }

  /** 押さえた花材の行を消す。削除の部品だけが、確かめたあとに呼ぶ（RD25）。 */
  public void deleteMaterial(String materialId) {
    materials.remove(materialId);
  }

  /** 押さえた花束を、構成と写真と一緒に消す。削除の部品だけが、確かめたあとに呼ぶ（RD25）。 */
  public void deleteBouquet(String bouquetId) {
    bouquets.remove(bouquetId);
  }

  private List<FieldError> errors(
      BouquetRegistration registration, Set<String> registeredMaterialIds, PhotoPlan photo) {
    List<FieldError> errors = new ArrayList<>(registration.validate(registeredMaterialIds));
    errors.addAll(photo.errors());
    return List.copyOf(errors);
  }

  /** 名前の欄にほかの誤りがなく、ほかの花材が同じ名前なら、duplicateName を名前の欄の誤りにする（BR18.2）。 */
  private List<FieldError> withDuplicateName(
      List<FieldError> errors, String name, String exceptMaterialId) {
    boolean nameChecked = errors.stream().noneMatch(error -> error.field().equals(NAME));
    if (!nameChecked || !materials.nameTaken(name, exceptMaterialId)) {
      return errors;
    }
    List<FieldError> withName = new ArrayList<>(errors);
    withName.addFirst(FieldError.duplicateName(NAME));
    return List.copyOf(withName);
  }

  private static <T> CatalogSaveResult<T> duplicateName() {
    return new CatalogSaveResult.InvalidInput<>(List.of(FieldError.duplicateName(NAME)));
  }

  private Optional<BouquetView> resent(String submissionKey) {
    if (submissionKey.isEmpty()) {
      return Optional.empty();
    }
    return bouquets.findBySubmissionKey(submissionKey).map(BouquetView::of);
  }

  /** 印の制約に当たったあと。1 回目は確定しているので読み直す。見つからなければ、混み合っていたことにする。 */
  private CatalogSaveResult<BouquetView> resentOrBusy(String submissionKey) {
    return resent(submissionKey)
        .<CatalogSaveResult<BouquetView>>map(CatalogSaveResult.Saved::new)
        .orElseGet(() -> new CatalogSaveResult.Busy<>(CatalogSaveResult.BusyReason.ROW));
  }

  /** 写真を取り替えるときだけ、中身を確かめる。席が 1.5 秒空かなければ {@link PhotoDecoderBusy}。 */
  private Optional<PhotoCheckResult> checkReplacement(PhotoInput photo) {
    if (photo.change() != PhotoInput.Change.REPLACE || photo.bytes() == null) {
      return Optional.empty();
    }
    return Optional.of(check(photo.bytes(), photo.screenUnreadable(), SAVE_WAIT));
  }

  /** 読み解きの席を待ってから読み解く。読み解きは、保存先とのつなぎを持たずに行う（PD16、LC14）。 */
  private PhotoCheckResult check(byte[] bytes, boolean screenUnreadable, Duration wait) {
    ImageDecoder standard = ImageDecoder.standard();
    ImageDecoder seated =
        (photo, dimensions) -> {
          if (!seats.tryTake(wait)) {
            throw new PhotoDecoderBusy();
          }
          try {
            standard.decode(photo, dimensions);
          } finally {
            seats.give();
          }
        };
    return new PhotoCheck(seated).check(bytes, screenUnreadable);
  }

  private static BouquetRegistration registration(BouquetInput input) {
    return new BouquetRegistration(
        input.name(),
        input.price(),
        input.recipe().stream()
            .map(line -> new BouquetRegistration.Line(line.materialId(), line.quantity()))
            .toList(),
        input.listed());
  }

  private static Set<String> recipeIds(BouquetRegistration registration) {
    return registration.recipe().stream()
        .map(BouquetRegistration.Line::materialId)
        .filter(id -> !id.isEmpty())
        .collect(Collectors.toCollection(LinkedHashSet::new));
  }

  /** 締め切りの 2 秒を、押さえる行の数で分ける。業務の部品は時計を読まないため（RD23 の読み替え）。 */
  private static Duration perRow(int rows) {
    return ROW_BUDGET.dividedBy(Math.max(rows, 1));
  }

  private static boolean matches(OptionalInt expected, int current) {
    return expected.isPresent() && expected.getAsInt() == current;
  }

  private <T> T inTransaction(Supplier<T> work) {
    return transactions.execute(_ -> work.get());
  }

  private static String newId() {
    return UUID.randomUUID().toString();
  }
}
