import 'package:app/app/app.dart';
import 'package:app/app/bootstrap/dependencies.dart';
import 'package:app/core/bridge/generated/frb_generated.dart';
import 'package:flutter/widgets.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

Future<void> main() async {
  WidgetsFlutterBinding.ensureInitialized();
  await RustLib.init();
  runApp(ProviderScope(overrides: appDependencies(), child: const App()));
}
