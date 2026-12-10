import 'dart:ui';

import 'package:flutter/widgets.dart';
import 'package:app/core/bridge/generated/api/mirror.dart';

/// Physical screen size of the device in pixels, portrait-normalised (width <= height), used by
/// "fit my screen". Reads the view, not the window, so split screen does not change it.
ScreenSpec deviceScreen(BuildContext context) {
  final view = View.of(context);
  final display = view.display;
  final size = display.size;
  final w = size.width.round();
  final h = size.height.round();
  return ScreenSpec(widthPx: w < h ? w : h, heightPx: w < h ? h : w);
}

/// Same as [deviceScreen] without a context (first view), for application code.
ScreenSpec? deviceScreenFromPlatform() {
  final views = PlatformDispatcher.instance.views;
  if (views.isEmpty) return null;
  final size = views.first.display.size;
  final w = size.width.round();
  final h = size.height.round();
  if (w == 0 || h == 0) return null;
  return ScreenSpec(widthPx: w < h ? w : h, heightPx: w < h ? h : w);
}
