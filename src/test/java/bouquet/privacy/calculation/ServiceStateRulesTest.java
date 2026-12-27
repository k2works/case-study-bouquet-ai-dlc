package bouquet.privacy.calculation;

import static org.assertj.core.api.Assertions.assertThat;

import bouquet.privacy.calculation.ServiceStateRules.Flag;
import bouquet.privacy.calculation.ServiceStateRules.Marker;
import bouquet.privacy.calculation.ServiceStateRules.Table;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("u8")
@DisplayName("休止の旗の決め方。印を先に、次に表（BR48.2）")
class ServiceStateRulesTest {
  @Test
  @DisplayName("印なしで表も休止でなければ、ふだんの起動")
  void normalStart() {
    var start = ServiceStateRules.decide(Marker.NONE, Table.NOT_SUSPENDED);

    assertThat(start.flag()).isEqualTo(Flag.NONE);
    assertThat(start.suspendInTable()).isFalse();
    assertThat(start.startRedo()).isFalse();
    assertThat(start.warnMarkerMissing()).isFalse();
    assertThat(start.isSuspended()).isFalse();
  }

  @Test
  @DisplayName("印なしで表が休止なら、休止のままにし、印がないことを警告する。自動では終えない")
  void suspendedWithoutMarker() {
    var start = ServiceStateRules.decide(Marker.NONE, Table.SUSPENDED);

    assertThat(start.flag()).isEqualTo(Flag.MARKER_MISSING);
    assertThat(start.warnMarkerMissing()).isTrue();
    assertThat(start.startRedo()).isFalse();
    assertThat(start.suspendInTable()).isFalse();
    assertThat(start.isSuspended()).isTrue();
  }

  @Test
  @DisplayName("印なしで表が読めないときは、旗を立てない（確かめの入口が失敗として示す）")
  void tableUnreadableWithoutMarker() {
    var start = ServiceStateRules.decide(Marker.NONE, Table.UNREADABLE);

    assertThat(start.flag()).isEqualTo(Flag.NONE);
    assertThat(start.isSuspended()).isFalse();
  }

  @Test
  @DisplayName("restoring は、表が何であっても読まず、書かず、消し直しもせず、休止の旗だけ立てる")
  void restoringIgnoresTheTable() {
    for (var table : Table.values()) {
      var start = ServiceStateRules.decide(Marker.RESTORING, table);

      assertThat(start.flag()).as("%s", table).isEqualTo(Flag.RESTORING);
      assertThat(start.suspendInTable()).isFalse();
      assertThat(start.startRedo()).isFalse();
      assertThat(start.isSuspended()).isTrue();
    }
  }

  @Test
  @DisplayName("redoing は、表が休止していなければ書き、どちらでも消し直しを始める")
  void redoingStartsTheRedo() {
    var fromNormal = ServiceStateRules.decide(Marker.REDOING, Table.NOT_SUSPENDED);
    var fromSuspended = ServiceStateRules.decide(Marker.REDOING, Table.SUSPENDED);
    var fromUnreadable = ServiceStateRules.decide(Marker.REDOING, Table.UNREADABLE);

    assertThat(fromNormal.flag()).isEqualTo(Flag.REDOING);
    assertThat(fromNormal.suspendInTable()).isTrue();
    assertThat(fromNormal.startRedo()).isTrue();
    assertThat(fromSuspended.suspendInTable()).isFalse();
    assertThat(fromSuspended.startRedo()).isTrue();
    assertThat(fromUnreadable.suspendInTable()).isTrue();
    assertThat(fromUnreadable.startRedo()).isTrue();
  }

  @Test
  @DisplayName("印が読めない、壊れているときは、restoring の印があるものとして扱う（安全の側）")
  void unreadableMarkerIsRestoring() {
    for (var table : Table.values()) {
      var start = ServiceStateRules.decide(Marker.UNREADABLE, table);

      assertThat(start.flag()).isEqualTo(Flag.RESTORING);
      assertThat(start.startRedo()).isFalse();
      assertThat(start.suspendInTable()).isFalse();
    }
  }
}
