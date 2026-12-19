package com.bouquet;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/** フレール・メモワール WEB ショップを起動します。 */
@SpringBootApplication
public class BouquetApplication {

  /** プログラムの入口です。 */
  public static void main(String[] args) {
    SpringApplication.run(BouquetApplication.class, args);
  }
}
