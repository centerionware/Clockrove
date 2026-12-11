import 'package:material_ui/material_ui.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../navigation/destination_row.dart';
import '../navigation/workspace_menu_button.dart';
import '../navigation/workspace_section.dart';
import 'board/board_view.dart';
import 'business_api.dart';
import 'job_navigation.dart';

export 'board/board_view.dart' show JobBoardScreen;

class JobScreen extends ConsumerWidget {
  const JobScreen({super.key, required this.jobId, required this.jobName});

  final String jobId;
  final String jobName;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final name = ref.watch(boardProvider(jobId)).value?.name ?? jobName;
    return WorkspaceSectionScope(
      section: jobWorkspaceSection(context, jobId: jobId, name: name),
      child: Scaffold(
        appBar: AppBar(
          title: Text(name),
          actions: const [WorkspaceMenuButton()],
        ),
        body: SafeArea(
          child: JobDestinations(
            jobId: jobId,
            name: name,
            onSelected: (screen) => Navigator.push<void>(
              context,
              MaterialPageRoute(builder: (_) => screen),
            ),
          ),
        ),
      ),
    );
  }
}

class JobDestinations extends StatelessWidget {
  const JobDestinations({
    super.key,
    required this.jobId,
    required this.name,
    required this.onSelected,
    this.boardSelected = false,
  });
  final String jobId, name;
  final ValueChanged<Widget> onSelected;
  final bool boardSelected;
  @override
  Widget build(BuildContext context) => ListView(
    shrinkWrap: true,
    children: [
      for (final destination in jobWorkspaceDestinations(
        context,
        jobId: jobId,
        jobName: name,
      ))
        DestinationRow(
          selected: boardSelected && destination.board,
          icon: destination.icon,
          label: destination.label,
          onTap: () => onSelected(destination.builder(context)),
        ),
    ],
  );
}
