package com.example.bouquet.storefrontui;

import com.example.bouquet.productcatalog.application.ListedBouquetView;
import com.example.bouquet.productcatalog.application.ProductCatalog;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

/** 商品一覧の写真（W27、BR20.7）。商品一覧にある花束の写真だけを返し、ほかは写真がないときと同じに断る。 */
@Controller
class BouquetPhotoController {

  private final ProductCatalog catalog;

  BouquetPhotoController(ProductCatalog catalog) {
    this.catalog = catalog;
  }

  @GetMapping(StorefrontAddresses.PHOTO)
  ResponseEntity<byte[]> showPhoto(@PathVariable String bouquetId) {
    boolean listed =
        catalog.listListedBouquets().stream()
            .map(ListedBouquetView::bouquetId)
            .anyMatch(bouquetId::equals);
    if (!listed) {
      return notFound();
    }
    return catalog
        .getPhoto(bouquetId)
        .map(photo ->
            ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(photo.mediaType()))
                .body(photo.bytes()))
        .orElseGet(BouquetPhotoController::notFound);
  }

  private static ResponseEntity<byte[]> notFound() {
    return ResponseEntity.status(HttpStatus.NOT_FOUND).build();
  }
}
