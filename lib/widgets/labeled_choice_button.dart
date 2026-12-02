import 'package:material_ui/material_ui.dart';

class LabeledChoiceButton extends StatelessWidget {
  const LabeledChoiceButton({
    super.key,
    required this.label,
    required this.icon,
    required this.selected,
    required this.onPressed,
  });

  final String label;
  final IconData icon;
  final bool selected;
  final VoidCallback? onPressed;

  @override
  Widget build(BuildContext context) {
    return Semantics(
      container: true,
      excludeSemantics: true,
      button: true,
      inMutuallyExclusiveGroup: true,
      selected: selected,
      enabled: onPressed != null,
      label: label,
      onTap: onPressed,
      child: OutlinedButton.icon(
        onPressed: onPressed,
        style: OutlinedButton.styleFrom(
          backgroundColor: selected
              ? Theme.of(context).colorScheme.secondaryContainer
              : null,
        ),
        icon: Icon(icon),
        label: Text(label),
      ),
    );
  }
}
