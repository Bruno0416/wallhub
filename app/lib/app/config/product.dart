/// Commercial identity, in one place. Internal code never uses the product name as an
/// identifier; UI text and platform labels read it from here. Must match `project.toml`
/// `[product] name` (checked by test/app/config/product_test.dart); Android reads the same
/// value through Gradle.
abstract final class Product {
  static const name = 'WallHub';
}
