package bouquet.web;

import static org.assertj.core.api.Assertions.assertThat;

import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.Set;
import java.util.TreeSet;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.web.bind.annotation.RequestParam;

@Tag("u5")
@DisplayName("実コードの @RequestParam の名前と、場所の許可の一覧の差を洗い出す（NFR3.27）")
class RequestParamNamesTest {

  @Test
  @DisplayName("画面が受け取る名前は、すべて「残す」か「残さない」のどちらかに決まっている")
  void everyRequestParamNameIsDecided() throws ClassNotFoundException {
    var names = requestParamNames();
    var decided = new TreeSet<String>();
    decided.addAll(SafeLocation.keptNames());
    decided.addAll(SafeLocation.droppedNames());

    var undecided = new TreeSet<>(names);
    undecided.removeAll(decided);

    assertThat(names).isNotEmpty();
    assertThat(undecided).as("一覧にも「残さない」にもない名前（残すか捨てるかを決めてから進む）").isEmpty();
  }

  @Test
  @DisplayName("実コードの名前の種類は、洗い出した 36 種より減っていない")
  void knowsTheStaffNames() throws ClassNotFoundException {
    assertThat(requestParamNames().size()).isGreaterThanOrEqualTo(36);
  }

  private static Set<String> requestParamNames() throws ClassNotFoundException {
    Set<String> names = new TreeSet<>();
    var classes =
        new ClassFileImporter()
            .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
            .importPackages("bouquet");
    for (var javaClass : classes) {
      Class<?> type = Class.forName(javaClass.getName());
      for (Method method : type.getDeclaredMethods()) {
        Arrays.stream(method.getParameters())
            .filter(parameter -> parameter.isAnnotationPresent(RequestParam.class))
            // 名前を持たない「全部の値」の受け取り（MultiValueMap）は、名前の一覧の対象ではない。
            .filter(parameter -> !java.util.Map.class.isAssignableFrom(parameter.getType()))
            .filter(parameter ->
                !org.springframework.util.MultiValueMap.class.isAssignableFrom(parameter.getType()))
            .forEach(parameter -> {
              var annotation = parameter.getAnnotation(RequestParam.class);
              var explicit = !annotation.name().isEmpty() ? annotation.name() : annotation.value();
              names.add(explicit.isEmpty() ? parameter.getName() : explicit);
            });
      }
    }
    return names;
  }
}
