package tech.overtondata.lantern.model;

import java.util.function.Function;

/** Something that the app knows, cannot see without root, or could not read. */
public sealed interface Fact<T> {
  record Known<T>(T content) implements Fact<T> {}

  record Locked<T>() implements Fact<T> {}

  record NotAvailable<T>(String reason) implements Fact<T> {}

  /** Changes the content of a known fact. The other two states stay as they are. */
  default <R> Fact<R> map(Function<T, R> change) {
    return switch (this) {
      case Known<T>(T content) -> new Known<>(change.apply(content));
      case Locked<T>() -> new Locked<>();
      case NotAvailable<T>(String reason) -> new NotAvailable<>(reason);
    };
  }
}
