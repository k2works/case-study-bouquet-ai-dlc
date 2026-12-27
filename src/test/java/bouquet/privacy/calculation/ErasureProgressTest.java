package bouquet.privacy.calculation;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("u8")
@DisplayName("求めの進み具合の移りと、止まった所ごとの続き（BR47.2、BR47.3）")
class ErasureProgressTest {
  @Test
  @DisplayName("移れるのは、確かめ中から行わなかったか実行する、実行するから完了だけ")
  void allowsOnlyTheDecidedMoves() {
    for (var from : ErasureProgress.values()) {
      for (var to : ErasureProgress.values()) {
        var allowed =
            (from == ErasureProgress.CHECKING
                    && (to == ErasureProgress.DECLINED || to == ErasureProgress.EXECUTING))
                || (from == ErasureProgress.EXECUTING && to == ErasureProgress.COMPLETED);
        assertThat(from.canMoveTo(to)).as("%s から %s", from, to).isEqualTo(allowed);
      }
    }
  }

  @Test
  @DisplayName("終わりの状態は、完了と行わなかったの 2 つ")
  void finishedStates() {
    assertThat(ErasureProgress.COMPLETED.isFinished()).isTrue();
    assertThat(ErasureProgress.DECLINED.isFinished()).isTrue();
    assertThat(ErasureProgress.CHECKING.isFinished()).isFalse();
    assertThat(ErasureProgress.EXECUTING.isFinished()).isFalse();
  }

  @Test
  @DisplayName("止まった所ごとの続き")
  void resumeActions() {
    assertThat(ErasureProgress.CHECKING.resumeAction())
        .isEqualTo(ErasureProgress.ResumeAction.CHECK_AGAIN);
    assertThat(ErasureProgress.EXECUTING.resumeAction())
        .isEqualTo(ErasureProgress.ResumeAction.EXECUTE);
    assertThat(ErasureProgress.DECLINED.resumeAction())
        .isEqualTo(ErasureProgress.ResumeAction.RESTORE_CUSTOMER);
    assertThat(ErasureProgress.COMPLETED.resumeAction())
        .isEqualTo(ErasureProgress.ResumeAction.NONE);
  }

  @Test
  @DisplayName("記録に書く名前と読み戻し。知らない名前は読めない")
  void wireNames() {
    for (var progress : ErasureProgress.values()) {
      assertThat(ErasureProgress.fromWire(progress.wireName())).contains(progress);
    }
    assertThat(ErasureProgress.CHECKING.wireName()).isEqualTo("checking");
    assertThat(ErasureProgress.fromWire("done")).isEmpty();
    assertThat(ErasureProgress.fromWire(null)).isEmpty();
  }
}
