package com.example.bouquet.staffui;

import com.example.bouquet.productcatalog.application.PhotoCheckAnswer;
import com.example.bouquet.productcatalog.application.PhotoContent;
import com.example.bouquet.productcatalog.application.ProductCatalog;
import com.example.bouquet.shared.operationlog.OperationLog;
import com.example.bouquet.staffaccess.application.Session;
import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import java.io.InputStream;
import java.time.OffsetDateTime;
import java.util.Optional;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.servlet.ModelAndView;

/** 写真を預ける、預かった写真と登録済みの写真を示す（W23、BR20.5、BR20.8）。 */
@Controller
class PhotosController {

  private static final String OPERATION = "holdPhoto";

  /** 入り口が通す量より、少しだけ多く読む。超えたことを知るにはそれで足りる。 */
  private static final int READ_LIMIT = 5_102_401;

  private final ProductCatalog catalog;
  private final PendingPhotos pendingPhotos;
  private final OperationLog operationLog;

  PhotosController(ProductCatalog catalog, PendingPhotos pendingPhotos, OperationLog operationLog) {
    this.catalog = catalog;
    this.pendingPhotos = pendingPhotos;
    this.operationLog = operationLog;
  }

  /** 中身のバイトだけを受け取り、確かめの結果と一緒に預かる。答えは写真の欄の部分。 */
  @PostMapping(StaffAddresses.PHOTO_UPLOAD)
  ModelAndView holdPhoto(
      HttpServletRequest request,
      @RequestHeader(name = "X-Photo-Name", required = false) String name,
      @RequestHeader(name = "X-Photo-Unreadable", required = false) String unreadable,
      @RequestAttribute(StaffScreenAdvice.SESSION) Session session,
      @RequestAttribute(StaffScreenAdvice.NOW) OffsetDateTime now)
      throws IOException {
    byte[] bytes;
    try (InputStream body = request.getInputStream()) {
      bytes = body.readNBytes(READ_LIMIT);
    }
    boolean screenUnreadable = "true".equals(unreadable);
    PhotoCheckAnswer answer = catalog.checkPhoto(bytes, screenUnreadable);
    if (answer instanceof PhotoCheckAnswer.Busy) {
      operationLog.busy(OPERATION, OperationLog.Reason.PHOTO_BUSY);
      ModelAndView busy = PhotoPane.view(PhotoPane.busy());
      busy.setStatus(HttpStatus.SERVICE_UNAVAILABLE);
      return busy;
    }
    PendingPhotos.Held.Content content =
        new PendingPhotos.Held.Content(bytes, answer, PhotoNames.decode(name), screenUnreadable);
    String pendingId = pendingPhotos.hold(session.sessionId(), session.loginName(), content, now);
    return PhotoPane.view(PhotoPane.held(pendingId, content));
  }

  /** 預かった、使える写真。預けたログイン中の状態にだけ返す。 */
  @GetMapping(StaffAddresses.PENDING_PHOTO)
  ResponseEntity<byte[]> showPendingPhoto(
      @PathVariable String pendingId,
      @RequestAttribute(StaffScreenAdvice.SESSION) Session session,
      @RequestAttribute(StaffScreenAdvice.NOW) OffsetDateTime now) {
    if (!PendingPhotos.isWellFormed(pendingId)) {
      return notFound();
    }
    return pendingPhotos
        .find(session.sessionId(), pendingId, now)
        .map(PendingPhotos.Held::content)
        .filter(PendingPhotos.Held.Content::usable)
        .map(PhotosController::pendingResponse)
        .orElseGet(PhotosController::notFound);
  }

  /** 登録済みの写真。「出さない」の花束の写真も返す。 */
  @GetMapping(StaffAddresses.BOUQUET_PHOTO)
  ResponseEntity<byte[]> showBouquetPhoto(@PathVariable String bouquetId) {
    return respond(catalog.getPhoto(bouquetId));
  }

  /** 写真の中身を、保存した形式の種類で返す。なければ空の 404。 */
  static ResponseEntity<byte[]> respond(Optional<PhotoContent> photo) {
    return photo
        .map(content -> image(content.mediaType(), content.bytes()))
        .orElseGet(PhotosController::notFound);
  }

  private static ResponseEntity<byte[]> pendingResponse(PendingPhotos.Held.Content content) {
    String format = ((PhotoCheckAnswer.Ok) content.answer()).format();
    return image("image/" + format, content.bytes());
  }

  private static ResponseEntity<byte[]> image(String mediaType, byte[] bytes) {
    return ResponseEntity.ok().contentType(MediaType.parseMediaType(mediaType)).body(bytes);
  }

  private static ResponseEntity<byte[]> notFound() {
    return ResponseEntity.status(HttpStatus.NOT_FOUND).build();
  }
}
