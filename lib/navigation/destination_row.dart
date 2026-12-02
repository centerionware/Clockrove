import 'package:flutter/material.dart';

class DestinationRow extends StatelessWidget {
  const DestinationRow({
    super.key,
    required this.icon,
    required this.label,
    required this.onTap,
    this.selected = false,
  });

  final IconData icon;
  final String label;
  final VoidCallback? onTap;
  final bool selected;

  @override
  Widget build(BuildContext context) => ListTile(
    leading: Icon(icon, size: 24),
    horizontalTitleGap: 12,
    title: Text(label),
    selected: selected,
    enabled: onTap != null,
    onTap: onTap,
  );
}
