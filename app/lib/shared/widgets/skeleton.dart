import 'package:flutter/widgets.dart';
import 'package:morph_expressive/morph_expressive.dart';

import '../../app/theme/theme.dart';

/// Drives the subtle loading pulse of every [SkeletonBox] below it with one
/// shared controller. Standalone boxes create their own.
///
/// Under reduced motion (MediaQuery.disableAnimations or the platform
/// accessibility features) nothing animates: boxes stay at their base colour.
class SkeletonPulse extends StatefulWidget {
  const SkeletonPulse({required this.child, super.key});

  final Widget child;

  @override
  State<SkeletonPulse> createState() => _SkeletonPulseState();
}

class _SkeletonPulseState extends State<SkeletonPulse>
    with SingleTickerProviderStateMixin {
  late final AnimationController _controller = AnimationController(
    vsync: this,
    duration: MotionDurations.extraLong4,
  );
  late final Animation<double> _curved = CurvedAnimation(
    parent: _controller,
    curve: MotionEasings.standard,
  );

  @override
  void didChangeDependencies() {
    super.didChangeDependencies();
    if (AppTheme.reduceMotionOf(context)) {
      _controller.stop();
      _controller.value = 0;
    } else if (!_controller.isAnimating) {
      _controller.repeat(reverse: true);
    }
  }

  @override
  void dispose() {
    _controller.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    return _PulseScope(animation: _curved, child: widget.child);
  }
}

class _PulseScope extends InheritedWidget {
  const _PulseScope({required this.animation, required super.child});

  final Animation<double> animation;

  static Animation<double>? maybeOf(BuildContext context) =>
      context.dependOnInheritedWidgetOfExactType<_PulseScope>()?.animation;

  @override
  bool updateShouldNotify(_PulseScope old) => animation != old.animation;
}

/// A placeholder rectangle for content that is still loading. Purely
/// decorative: excluded from semantics (give the surrounding list or grid a
/// semantic label instead).
class SkeletonBox extends StatelessWidget {
  const SkeletonBox({
    this.width,
    this.height,
    this.radius = ShapeTokens.medium,
    super.key,
  });

  final double? width;
  final double? height;
  final double radius;

  @override
  Widget build(BuildContext context) {
    final _SkeletonShape shape = _SkeletonShape(
      width: width,
      height: height,
      radius: radius,
    );
    return _PulseScope.maybeOf(context) == null
        ? SkeletonPulse(child: shape)
        : shape;
  }
}

class _SkeletonShape extends StatelessWidget {
  const _SkeletonShape({
    required this.width,
    required this.height,
    required this.radius,
  });

  final double? width;
  final double? height;
  final double radius;

  @override
  Widget build(BuildContext context) {
    final Animation<double> animation = _PulseScope.maybeOf(context)!;
    final MorphColorScheme colors = MorphTheme.of(context).colorScheme;
    final ColorTween tween = ColorTween(
      begin: colors.surfaceContainerHigh,
      end: colors.surfaceContainerHighest,
    );
    return ExcludeSemantics(
      child: AnimatedBuilder(
        animation: animation,
        builder: (BuildContext context, Widget? _) {
          return DecoratedBox(
            decoration: BoxDecoration(
              color: tween.evaluate(animation),
              borderRadius: BorderRadius.circular(radius),
            ),
            child: SizedBox(width: width, height: height),
          );
        },
      ),
    );
  }
}

/// A non-scrolling grid of [SkeletonBox] tiles that matches the wallpaper grid
/// metrics (gutter and radius by density, 9:16 tiles by default).
class SkeletonGrid extends StatelessWidget {
  const SkeletonGrid({
    required this.columns,
    this.itemCount = 6,
    this.gutter = SpacingTokens.gridGutterComfortable,
    this.radius = ShapeTokens.thumbnailComfortable,
    this.aspectRatio = 9 / 16,
    this.padding = EdgeInsets.zero,
    this.semanticLabel,
    super.key,
  }) : assert(columns > 0),
       assert(itemCount >= 0);

  final int columns;
  final int itemCount;
  final double gutter;
  final double radius;
  final double aspectRatio;
  final EdgeInsetsGeometry padding;

  /// Localized "Loading" label announced once for the whole grid.
  final String? semanticLabel;

  @override
  Widget build(BuildContext context) {
    Widget grid = SkeletonPulse(
      child: GridView.builder(
        shrinkWrap: true,
        primary: false,
        padding: padding,
        physics: const NeverScrollableScrollPhysics(),
        itemCount: itemCount,
        gridDelegate: SliverGridDelegateWithFixedCrossAxisCount(
          crossAxisCount: columns,
          mainAxisSpacing: gutter,
          crossAxisSpacing: gutter,
          childAspectRatio: aspectRatio,
        ),
        itemBuilder: (BuildContext context, int index) =>
            SkeletonBox(radius: radius),
      ),
    );
    if (semanticLabel != null) {
      grid = Semantics(container: true, label: semanticLabel, child: grid);
    }
    return grid;
  }
}
